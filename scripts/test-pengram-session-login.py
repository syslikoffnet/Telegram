#!/usr/bin/env python3
"""Session-file login hardening. The imported auth key becomes a permanent
key of the target slot, so the whole flow must be fail-safe: no other slot
may be touched, the target slot must never be left half-logged-in, key
material must be wiped on every exit path, and a file whose declared owner
disagrees with the server must not log in. Pins here guard the order of
cleanup -> import -> verify and the rollback of the pre-set userId."""
import pathlib

ROOT = pathlib.Path(__file__).resolve().parent.parent
failures = []


def check(cond, label):
    if cond:
        print("OK  ", label)
    else:
        failures.append(label)
        print("FAIL", label)


def read(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


login = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramSessionLogin.java")
formats = read("TMessagesProj/src/main/java/org/telegram/messenger/PengramSessionFormats.java")
activity = read("TMessagesProj/src/main/java/org/telegram/ui/LoginActivity.java")
native = read("TMessagesProj/jni/tgnet/ConnectionsManager.cpp")

# --- import order inside connect(): cleanup BEFORE import, userId before request ---
connect_at = login.index("private static void connect(final Flow flow)")
cleanup_at = login.index("manager.cleanup(true);", connect_at)
import_at = login.index("manager.importAuthorization(", connect_at)
userid_at = login.index("manager.setUserId(session.userId);", connect_at)
request_at = login.index("manager.sendRequest(request,", connect_at)
check(cleanup_at < import_at, "connect(): stale key cleaned before import")
check(import_at < userid_at < request_at,
      "connect(): known userId is handed to the native layer before the verify request")

# --- owner mismatch: server answers a different user than the file declares ---
check("user.id != session.userId" in login, "owner mismatch guard exists")
check('fail(flow, "invalid_key")' in login, "owner mismatch refuses the login without retry")
check(login.count("manager.setUserId(0);") >= 2,
      "pre-set userId is rolled back on both failure paths")

# --- exactly one retry, only for transient codes, after a delay ---
check("!flow.retried" in login, "single-retry latch present")
check("}, 1500);" in login, "retry is delayed")
check('"key_duplicated".equals(code)' in login and '"network_error".equals(code)' in login
      and '"session_revoked".equals(code)' in login,
      "retry covers duplicated/network/revoked only")

# --- success/failure hygiene ---
check("PengramLocalKeep.clearLocalOnly(flow.account, true);" in login,
      "success clears the stale local-only marker for the slot")
succeed_at = login.index("private static void succeed(Flow flow")
check(login.index("clearLocalOnly", succeed_at) < login.index("onSuccess(authorization)", succeed_at),
      "marker is cleared before onSuccess reaches the UI flow")
check(login.count("flow.session.clear();") >= 3,
      "session key material is wiped on success, failure and cancel")

# --- slot protections at start() ---
check('listener.onError("key_duplicated")' in login,
      "same permanent key in another slot is refused")
check('listener.onError("no_slot")' in login,
      "occupied activated slot refuses a foreign file")
check("a != targetAccount" in login, "duplicate scan skips the target slot itself")

# --- authKeyId: SHA-1 low 64 bits, bytes 19..12 big-endian ---
check('MessageDigest.getInstance("SHA-1")' in login and "a = 19; a >= 12" in login,
      "authKeyId is bytes 19..12 of SHA-1(key)")
check("authKey.length != 256" in login, "authKeyId rejects non-256-byte keys")

# --- native import: validation + permanent key + persisted config ---
native_at = native.index("void ConnectionsManager::importAuthorization")
native_body = native[native_at:native_at + 900]
check("datacenterId < 1 || datacenterId > 5" in native_body, "native import validates DC range")
check("authKey.size() != 256" in native_body and "authKeyId == 0" in native_body,
      "native import validates key size and id")
check("setPermanentAuthKey" in native_body and "saveConfig();" in native_body,
      "native import stores a permanent key and persists config")

# --- parser limits and integrity (formats) ---
check("MAX_INPUT = 512L * 1024 * 1024" in formats, "input size cap is 512 MB")
check("MAX_RECORD = 1024 * 1024" in formats, "single record cap is 1 MB")
check("MAX_ENTRIES = 50000" in formats, "archive entry cap is 50000")
check('name.contains("..")' in formats, "zip entries with traversal are rejected")
check('"ambiguous_session"' in formats, "multi-row sqlite session is rejected as ambiguous")
check("password.length == 0 ? 1 : 100000" in formats,
      "tdata local key: 1 PBKDF2 iteration without passcode, 100000 with")
check("check[a] != messageKey[a]" in formats, "tdata decrypt verifies SHA-1 prefix before trusting plaintext")
check('"password_tdata"' in formats, "passcode-locked tdata is refused explicitly")

# --- UI side: temp copy always deleted, size enforced during copy ---
check("PengramSessionFormats.MAX_INPUT" in activity, "picker copy enforces the size cap while streaming")
check('failure = "invalid_file"' in activity, "picker copy failures map to a safe error code")
temp_at = activity.index("pengram_session_import.tmp")
finally_at = activity.index("finally {", temp_at)
check("temp.delete();" in activity[finally_at:finally_at + 600],
      "temp session copy is deleted in finally")

if failures:
    print(f"\n{len(failures)} FAILURES")
    raise SystemExit(1)
print("\nALL OK")
