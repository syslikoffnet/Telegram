#include "PengramDesync.h"

#include <cstring>
#include <cstdlib>
#include <mutex>
#include <atomic>
#include <unordered_map>
#include <dlfcn.h>
#include <ctime>
#include <errno.h>
#include <unistd.h>
#include <sys/socket.h>
#include <netinet/in.h>
#include <netinet/tcp.h>

#ifndef TCP_REPAIR
#define TCP_REPAIR 19
#endif
#ifndef TCP_REPAIR_QUEUE
#define TCP_REPAIR_QUEUE 20
#endif
#ifndef TCP_QUEUE_SEQ
#define TCP_QUEUE_SEQ 21
#endif
#ifndef TCP_SEND_QUEUE
#define TCP_SEND_QUEUE 2
#endif

namespace PengramDesync {

    static std::mutex paramsMutex;
    static Params currentParams;
    static int fakeSupported = 0;

    // Pengram (13.5.0): движок MTProto переехал в Rust, и сокеты больше не
    // проходят через tgnet. Десинк вешается перехватом libc-вызовов внутри
    // нашей же .so: connect помечает дескрипторы Telegram (порты DC), а
    // send/sendmsg для первых firstPackets отправок уходят через
    // sendDesynced. Всё остальное — прозрачная пересылка в настоящие вызовы.
    // Выключенный десинк = только атомарная проверка флага на каждом send.
    static std::atomic<bool> enabledFast{false};

    namespace {

        using SendFn = ssize_t (*)(int, const void *, size_t, int);
        using SendmsgFn = ssize_t (*)(int, const struct msghdr *, int);
        using ConnectFn = int (*)(int, const struct sockaddr *, socklen_t);
        using CloseFn = int (*)(int);

        SendFn realSendFn = nullptr;
        SendmsgFn realSendmsgFn = nullptr;
        ConnectFn realConnectFn = nullptr;
        CloseFn realCloseFn = nullptr;
        std::once_flag resolveOnce;

        void resolveReal() {
            std::call_once(resolveOnce, [] {
                realSendFn = (SendFn) dlsym(RTLD_NEXT, "send");
                realSendmsgFn = (SendmsgFn) dlsym(RTLD_NEXT, "sendmsg");
                realConnectFn = (ConnectFn) dlsym(RTLD_NEXT, "connect");
                realCloseFn = (CloseFn) dlsym(RTLD_NEXT, "close");
            });
        }

        ssize_t sendRaw(int fd, const void *buf, size_t len, int flags) {
            resolveReal();
            return realSendFn(fd, buf, len, flags);
        }

        struct TrackedFd {
            int family = AF_INET;
            int32_t sent = 0;
        };
        std::mutex trackedMutex;
        std::unordered_map<int, TrackedFd> trackedFds;
        std::atomic<int> trackedCount{0};

        void trackFd(int fd, int family) {
            std::lock_guard<std::mutex> lock(trackedMutex);
            auto it = trackedFds.find(fd);
            if (it == trackedFds.end()) {
                trackedFds.emplace(fd, TrackedFd{family, 0});
                trackedCount.fetch_add(1);
            } else {
                it->second.family = family;
                it->second.sent = 0;
            }
        }

        void untrackFd(int fd) {
            if (trackedCount.load() == 0) {
                return;
            }
            std::lock_guard<std::mutex> lock(trackedMutex);
            if (trackedFds.erase(fd) > 0) {
                trackedCount.fetch_sub(1);
            }
        }

        // true — вызов надо десинхронизировать; заодно считает отправку.
        bool takeDesyncSlot(int fd, bool &ipv6) {
            std::lock_guard<std::mutex> lock(trackedMutex);
            auto it = trackedFds.find(fd);
            if (it == trackedFds.end()) {
                return false;
            }
            ipv6 = it->second.family == AF_INET6;
            const int32_t sent = it->second.sent++;
            Params params;
            {
                std::lock_guard<std::mutex> paramsLock(paramsMutex);
                params = currentParams;
            }
            return sent < params.firstPackets;
        }

    } // namespace

    void set(const Params &params) {
        std::lock_guard<std::mutex> lock(paramsMutex);
        currentParams = params;
        if (currentParams.firstPackets < 1) {
            currentParams.firstPackets = 1;
        } else if (currentParams.firstPackets > 8) {
            currentParams.firstPackets = 8;
        }
        if (currentParams.delayMs < 0) {
            currentParams.delayMs = 0;
        } else if (currentParams.delayMs > 100) {
            currentParams.delayMs = 100;   // пауза на сетевом потоке, больше нельзя
        }
        if (currentParams.fakeTtl < 1) {
            currentParams.fakeTtl = 1;
        } else if (currentParams.fakeTtl > 16) {
            currentParams.fakeTtl = 16;
        }
        enabledFast.store(currentParams.enabled);
    }

    Params get() {
        std::lock_guard<std::mutex> lock(paramsMutex);
        return currentParams;
    }

    bool isEnabled() {
        std::lock_guard<std::mutex> lock(paramsMutex);
        return currentParams.enabled;
    }

    int fakeSupport() {
        std::lock_guard<std::mutex> lock(paramsMutex);
        return fakeSupported;
    }

    /** позиция разреза: отрицательная считается с конца, 0 и выходящие за край — игнорируются */
    static size_t normalizePos(int32_t pos, size_t size, bool randomize) {
        if (pos == 0) {
            return 0;
        }
        long value = pos > 0 ? pos : (long) size + pos;
        if (randomize) {
            value += (random() % 7) - 3;
        }
        if (value <= 0 || (size_t) value >= size) {
            return 0;
        }
        return (size_t) value;
    }

    static void sleepMs(int32_t ms) {
        if (ms <= 0) {
            return;
        }
        struct timespec ts;
        ts.tv_sec = ms / 1000;
        ts.tv_nsec = (long) (ms % 1000) * 1000000L;
        nanosleep(&ts, nullptr);
    }

    /**
     * Фейковый сегмент: отправляем мусор с TTL, которого хватит до DPI, но не до
     * сервера, и откатываем номер последовательности назад — сервер ничего не
     * заметит, а DPI увидит «не тот» поток. Работает только при наличии
     * TCP_REPAIR (CAP_NET_ADMIN), иначе тихо отключается навсегда.
     */
    static bool sendFake(int fd, const uint8_t *data, size_t size, int32_t ttl, bool ipv6) {
        if (fakeSupported < 0 || size == 0) {
            return false;
        }
        int on = 1;
        if (setsockopt(fd, IPPROTO_TCP, TCP_REPAIR, &on, sizeof(on)) != 0) {
            std::lock_guard<std::mutex> lock(paramsMutex);
            fakeSupported = -1;
            return false;
        }
        int queue = TCP_SEND_QUEUE;
        uint32_t seq = 0;
        socklen_t seqLen = sizeof(seq);
        bool ok = setsockopt(fd, IPPROTO_TCP, TCP_REPAIR_QUEUE, &queue, sizeof(queue)) == 0
                  && getsockopt(fd, IPPROTO_TCP, TCP_QUEUE_SEQ, &seq, &seqLen) == 0;
        int off = 0;
        if (!ok) {
            setsockopt(fd, IPPROTO_TCP, TCP_REPAIR, &off, sizeof(off));
            std::lock_guard<std::mutex> lock(paramsMutex);
            fakeSupported = -1;
            return false;
        }
        setsockopt(fd, IPPROTO_TCP, TCP_REPAIR, &off, sizeof(off));

        int savedTtl = 0;
        socklen_t ttlLen = sizeof(savedTtl);
        const int level = ipv6 ? IPPROTO_IPV6 : IPPROTO_IP;
        const int option = ipv6 ? IPV6_UNICAST_HOPS : IP_TTL;
        getsockopt(fd, level, option, &savedTtl, &ttlLen);
        int fakeTtl = ttl;
        setsockopt(fd, level, option, &fakeTtl, sizeof(fakeTtl));

        uint8_t junk[64];
        const size_t junkSize = size < sizeof(junk) ? size : sizeof(junk);
        for (size_t a = 0; a < junkSize; ++a) {
            junk[a] = (uint8_t) (random() & 0xff);
        }
        sendRaw(fd, junk, junkSize, MSG_NOSIGNAL);

        if (savedTtl > 0) {
            setsockopt(fd, level, option, &savedTtl, sizeof(savedTtl));
        }
        // откатываем номер последовательности на место: настоящие данные уйдут туда же,
        // куда ушёл фейк, и сервер увидит только их
        setsockopt(fd, IPPROTO_TCP, TCP_REPAIR, &on, sizeof(on));
        setsockopt(fd, IPPROTO_TCP, TCP_REPAIR_QUEUE, &queue, sizeof(queue));
        setsockopt(fd, IPPROTO_TCP, TCP_QUEUE_SEQ, &seq, sizeof(seq));
        setsockopt(fd, IPPROTO_TCP, TCP_REPAIR, &off, sizeof(off));
        {
            std::lock_guard<std::mutex> lock(paramsMutex);
            fakeSupported = 1;
        }
        return true;
    }

    ssize_t sendDesynced(int fd, const uint8_t *data, size_t size, bool ipv6) {
        const Params params = get();
        if (!params.enabled || size < 4) {
            return sendRaw(fd, data, size, 0);
        }

        if (params.noDelay) {
            int on = 1;
            setsockopt(fd, IPPROTO_TCP, TCP_NODELAY, &on, sizeof(on));
        }
        if (params.fake) {
            sendFake(fd, data, size, params.fakeTtl, ipv6);
        }

        // собираем границы кусков
        size_t cuts[3];
        int cutCount = 0;
        const int32_t raw[3] = {params.split1, params.split2, params.split3};
        for (int a = 0; a < 3; ++a) {
            const size_t pos = normalizePos(raw[a], size, params.randomSplit);
            if (pos == 0) {
                continue;
            }
            bool duplicate = false;
            for (int b = 0; b < cutCount; ++b) {
                if (cuts[b] == pos) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                cuts[cutCount++] = pos;
            }
        }
        // по возрастанию (их максимум три)
        for (int a = 0; a < cutCount; ++a) {
            for (int b = a + 1; b < cutCount; ++b) {
                if (cuts[b] < cuts[a]) {
                    const size_t tmp = cuts[a];
                    cuts[a] = cuts[b];
                    cuts[b] = tmp;
                }
            }
        }
        if (cutCount == 0) {
            return sendRaw(fd, data, size, 0);
        }

        size_t offset = 0;
        for (int a = 0; a <= cutCount; ++a) {
            const size_t end = a < cutCount ? cuts[a] : size;
            if (end <= offset) {
                continue;
            }
            const size_t want = end - offset;
            const ssize_t sent = sendRaw(fd, data + offset, want, 0);
            if (sent < 0) {
                // сокет неблокирующий: если часть уже ушла, честно вернём её,
                // остальное уедет следующим вызовом
                return offset > 0 ? (ssize_t) offset : -1;
            }
            offset += (size_t) sent;
            if ((size_t) sent < want) {
                // ядро приняло меньше, чем просили — дальше резать нечего
                return (ssize_t) offset;
            }
            if (a < cutCount) {
                if (params.oob) {
                    const uint8_t urgent = (uint8_t) params.oobChar;
                    sendRaw(fd, &urgent, 1, MSG_OOB);
                }
                sleepMs(params.delayMs);
            }
        }
        return (ssize_t) offset;
    }
}

// Pengram (13.5.0): перехват libc-вызовов движка (см. комментарий у trackedFds).
// Определения живут в этой .so и потому обслуживают статические вызовы из
// Rust-движка внутри libtmessages; наружу exports.map их прячет.

extern "C" ssize_t send(int fd, const void *buf, size_t len, int flags) {
    if (PengramDesync::enabledFast.load()) {
        bool ipv6 = false;
        if (PengramDesync::takeDesyncSlot(fd, ipv6)) {
            return PengramDesync::sendDesynced(fd, (const uint8_t *) buf, len, ipv6);
        }
    }
    return PengramDesync::sendRaw(fd, buf, len, flags);
}

extern "C" ssize_t sendmsg(int fd, const struct msghdr *msg, int flags) {
    if (PengramDesync::enabledFast.load() && msg != nullptr && msg->msg_iovlen == 1
            && (flags & ~MSG_NOSIGNAL) == 0) {
        bool ipv6 = false;
        if (PengramDesync::takeDesyncSlot(fd, ipv6)) {
            return PengramDesync::sendDesynced(fd, (const uint8_t *) msg->msg_iov[0].iov_base,
                                                msg->msg_iov[0].iov_len, ipv6);
        }
    }
    PengramDesync::resolveReal();
    return PengramDesync::realSendmsgFn(fd, msg, flags);
}

extern "C" int connect(int fd, const struct sockaddr *addr, socklen_t len) {
    PengramDesync::resolveReal();
    const int result = PengramDesync::realConnectFn(fd, addr, len);
    if (addr != nullptr && (addr->sa_family == AF_INET || addr->sa_family == AF_INET6)) {
        uint16_t port = 0;
        if (addr->sa_family == AF_INET) {
            port = ntohs(((const struct sockaddr_in *) addr)->sin_port);
        } else {
            port = ntohs(((const struct sockaddr_in6 *) addr)->sin6_port);
        }
        if (port == 443 || port == 5222 || port == 80 || port == 8443) {
            PengramDesync::trackFd(fd, addr->sa_family);
        }
    }
    return result;
}

extern "C" int close(int fd) {
    PengramDesync::untrackFd(fd);
    PengramDesync::resolveReal();
    return PengramDesync::realCloseFn(fd);
}
