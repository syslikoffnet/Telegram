package org.telegram.messenger;
import org.telegram.tlgen.*;

import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_stars;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;

/**
 * Старые безлимитные подарки, убранные сервером из каталога
 * {@code payments.getStarGifts}, но всё ещё продающиеся по
 * {@code inputInvoiceStarGift} (отправка идёт обычным стоковым путём
 * через SendGiftSheet/buyStarGift — сервер остаётся финальным арбитром:
 * если подарок больше не продаётся, сервер отклонит платёжную форму).
 *
 * <p>Механизм: в каталог StarsController подмешиваются клоны донорского
 * подарка из серверного ответа с подменёнными id/ценой/стикером.
 * Стикер берётся из публичного пака {@code DeletedGiftsStickers} по
 * зафиксированному индексу документа; до загрузки пака используется
 * стикер донора, после загрузки пака стикеры клонов обновляются и
 * витрина перерисовывается по {@code starGiftsLoaded}. Подарки,
 * уже присутствующие в серверном каталоге, не дублируются (их показывает
 * сток, включая серые распроданные), а в БД-кэш каталога клоны не
 * записываются (фильтр в {@code StarsController.saveStarGiftsCached}).
 */
public class PengramLegacyGifts {

    private static final String STICKER_PACK = "DeletedGiftsStickers";
    /** Как в оригинальной витрине: старые подарки шли сразу после первых. */
    private static final int INSERT_POSITION = 11;

    private static class Spec {
        final long id;
        final long price;
        final int stickerNumber;
        // Не null только у Ангельского мишки: его стикера нет в паке
        // DeletedGiftsStickers — анимация зашита в приложение (assets).
        final String bundledAsset;

        Spec(long id, long price, int stickerNumber) {
            this(id, price, stickerNumber, null);
        }

        Spec(long id, long price, int stickerNumber, String bundledAsset) {
            this.id = id;
            this.price = price;
            this.stickerNumber = stickerNumber;
            this.bundledAsset = bundledAsset;
        }
    }

    // id, цена в звёздах, индекс документа в паке DeletedGiftsStickers
    // (documents[0] — служебный, нумерация подарков начинается с 1).
    private static final Spec[] SPECS = {
            new Spec(5956217000635139069L, 50, 1),
            new Spec(5922558454332916696L, 50, 2),
            new Spec(5800655655995968830L, 50, 3),
            new Spec(5866352046986232958L, 50, 4),
            new Spec(5801108895304779062L, 50, 5),
            new Spec(5893356958802511476L, 50, 6),
            new Spec(5935895822435615975L, 50, 7),
            new Spec(5969796561943660080L, 50, 8),
            new Spec(6026193266406327981L, 50, 9),
            new Spec(5974210632977745012L, 50, 10),
            new Spec(6046178578163303744L, 50, 11),
            new Spec(5868290979907241513L, 50, 0, "pengram/gift_5868290979907241513.tgs"), // Ангельский мишка
    };

    private static final HashMap<Long, Spec> SPEC_BY_ID = new HashMap<>();
    private static final HashMap<Long, TLRPC.Document> bundledDocs = new HashMap<>();
    private static final HashSet<Long> SPEC_IDS = new HashSet<>();

    static {
        for (Spec spec : SPECS) {
            SPEC_BY_ID.put(spec.id, spec);
            SPEC_IDS.add(spec.id);
        }
    }

    private static final Object LOCK = new Object();
    private static final ArrayList<TLRPC.Document>[] packDocs = new ArrayList[UserConfig.MAX_ACCOUNT_COUNT];
    private static final boolean[] packLoading = new boolean[UserConfig.MAX_ACCOUNT_COUNT];
    private static final ArrayList<TL_stars.TL_starGift>[] injectedClones = new ArrayList[UserConfig.MAX_ACCOUNT_COUNT];

    static {
        for (int i = 0; i < UserConfig.MAX_ACCOUNT_COUNT; i++) {
            injectedClones[i] = new ArrayList<>();
        }
    }

    public static boolean isLegacyGiftId(long id) {
        return SPEC_IDS.contains(id);
    }

    /**
     * Подмешивает старые подарки в загруженный каталог (список StarsController).
     * Вызывается при каждой загрузке каталога — из кэша и с сервера.
     */
    public static void injectIntoCatalog(int account, ArrayList<TL_stars.StarGift> gifts) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT || gifts == null || gifts.isEmpty()) {
            return;
        }
        ensurePackLoaded(account);

        TL_stars.TL_starGift donor = null;
        final HashSet<Long> existingIds = new HashSet<>();
        for (int i = 0; i < gifts.size(); i++) {
            final TL_stars.StarGift gift = gifts.get(i);
            existingIds.add(gift.id);
            if (donor == null && gift instanceof TL_stars.TL_starGift && gift.sticker != null) {
                donor = (TL_stars.TL_starGift) gift;
            }
        }
        if (donor == null) {
            return;
        }

        final ArrayList<TL_stars.TL_starGift> clones = new ArrayList<>();
        int pos = Math.min(INSERT_POSITION, gifts.size());
        for (Spec spec : SPECS) {
            if (existingIds.contains(spec.id)) {
                continue;
            }
            final TL_stars.TL_starGift clone = cloneGift(donor);
            if (clone == null) {
                continue;
            }
            applySpec(account, clone, spec, donor);
            gifts.add(pos++, clone);
            clones.add(clone);
        }

        synchronized (LOCK) {
            injectedClones[account].clear();
            injectedClones[account].addAll(clones);
        }
    }

    private static void applySpec(int account, TL_stars.TL_starGift clone, Spec spec, TL_stars.TL_starGift donor) {
        clone.id = spec.id;
        clone.stars = spec.price;
        clone.sticker = spec.bundledAsset != null
                ? bundledStickerDocument(spec)
                : stickerFor(account, spec.stickerNumber, donor.sticker);
        clone.attributes = new ArrayList<>();

        clone.limited = false;
        clone.sold_out = false;
        clone.birthday = false;
        clone.require_premium = false;
        clone.resale_ton_only = false;
        clone.limited_per_user = false;
        clone.peer_color_available = false;
        clone.can_upgrade = false;
        clone.auction = false;
        clone.is_new = false;
        clone.theme_available = false;
        clone.burned = false;
        clone.crafted = false;
        clone.onchain_sale = false;
        clone.fixed_sale = false;
        clone.my_sale = false;

        clone.per_user_total = 0;
        clone.per_user_remains = 0;
        clone.locked_until_date = 0;
        clone.availability_remains = 0;
        clone.availability_total = 0;
        clone.availability_issued = 0;
        clone.availability_resale = 0;
        clone.convert_stars = 0;
        clone.first_sale_date = 0;
        clone.last_sale_date = 0;
        clone.upgrade_stars = 0;
        clone.resell_min_stars = 0;
        clone.fee_bps = 0;
        clone.num = 0;
        clone.offer_min_stars = 0;
        clone.offer_min_amount = 0;
        clone.gifts_per_round = 0;
        clone.auction_start_date = 0;
        clone.upgrade_variants = 0;
        clone.craft_chance_permille = 0;
        clone.value_amount = 0;
        clone.value_usd_amount = 0;

        clone.title = "";
        clone.flags &= ~(1 << 5); // FLAG_5: у подарка нет заголовка
        clone.slug = null;
        clone.auction_slug = null;
        clone.value_currency = null;
        clone.owner_name = null;
        clone.owner_address = null;
        clone.gift_address = null;
        clone.background = null;
        clone.theme_peer = null;
        clone.peer_color = null;
        clone.host_id = null;
        clone.owner_id = null;
        clone.released_by = null;
        clone.resell_amount = null;
    }

    private static TL_stars.TL_starGift cloneGift(TL_stars.TL_starGift donor) {
        try {
            final NativeByteBuffer buffer = new NativeByteBuffer(donor.getObjectSize());
            donor.serializeToStream(buffer);
            buffer.rewind();
            final TL_stars.TL_starGift clone = (TL_stars.TL_starGift) TL_stars.StarGift.TLdeserialize(
                    buffer, buffer.readInt32(true), true);
            buffer.reuse();
            return clone;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    private static TLRPC.Document bundledStickerDocument(Spec spec) {
        synchronized (LOCK) {
            final TLRPC.Document existing = bundledDocs.get(spec.id);
            if (existing != null) {
                return existing;
            }
            final TLRPC.Document document = new TLRPC.TL_document();
            // Отрицательный id: настоящие документы Telegram всегда с id > 0,
            // коллизий с серверным кэшем быть не может.
            document.id = -spec.id;
            document.dc_id = 4;
            document.file_name = "gift_" + spec.id + ".tgs";
            document.mime_type = "application/x-tgsticker";
            document.thumbs = new ArrayList<>();
            final TLRPC.TL_documentAttributeSticker attr = new TLRPC.TL_documentAttributeSticker();
            attr.alt = "\uD83E\uDDF8";
            attr.stickerset = new TLGen_InputStickerSet_inputStickerSetEmpty();
            document.attributes = new ArrayList<>();
            document.attributes.add(attr);
            ensureBundledFile(document, spec);
            bundledDocs.put(spec.id, document);
            return document;
        }
    }

    /**
     * Кладёт зашитую анимацию туда, где FileLoader ищет локальный файл
     * документа (имя — {@code dc_id_id.ext} в MEDIA_DIR_CACHE): ImageReceiver
     * находит файл локально и играет его как обычный стикерный документ.
     * Копирование 52 КБ делается один раз, при первой инъекции каталога.
     */
    private static void ensureBundledFile(TLRPC.Document document, Spec spec) {
        try {
            final File dir = FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE);
            if (dir == null) {
                return;
            }
            final File target = new File(dir, FileLoader.getAttachFileName(document));
            if (target.exists() && document.size > 0 && target.length() == document.size) {
                return;
            }
            try (InputStream in = ApplicationLoader.applicationContext.getAssets().open(spec.bundledAsset);
                 FileOutputStream out = new FileOutputStream(target)) {
                final byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
            document.size = target.length();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static TLRPC.Document stickerFor(int account, int stickerNumber, TLRPC.Document fallback) {
        final ArrayList<TLRPC.Document> docs;
        synchronized (LOCK) {
            docs = packDocs[account];
        }
        if (docs == null || docs.isEmpty()) {
            return fallback;
        }
        final int idx = stickerNumber >= 1
                ? Math.min(stickerNumber, docs.size() - 1)
                : Math.max(0, Math.min(stickerNumber, docs.size() - 1));
        return docs.get(idx);
    }

    public static void ensurePackLoaded(int account) {
        if (account < 0 || account >= UserConfig.MAX_ACCOUNT_COUNT) {
            return;
        }
        synchronized (LOCK) {
            if (packDocs[account] != null || packLoading[account]) {
                return;
            }
            try {
                final TLRPC.TL_messages_stickerSet cached =
                        MediaDataController.getInstance(account).getStickerSetByName(STICKER_PACK);
                if (cached != null && cached.documents != null && !cached.documents.isEmpty()) {
                    packDocs[account] = new ArrayList<>(cached.documents);
                    return;
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            packLoading[account] = true;
        }

        final TLMethod_messages_getStickerSet req = new TLMethod_messages_getStickerSet();
        final TLGen_InputStickerSet_inputStickerSetShortName input = new TLGen_InputStickerSet_inputStickerSetShortName();
        input.short_name = STICKER_PACK;
        req.stickerset = input;
        req.hash = 0;
        ConnectionsManager.getInstance(account).sendRequest(req, (res, err) -> AndroidUtilities.runOnUIThread(() -> {
            synchronized (LOCK) {
                packLoading[account] = false;
            }
            if (!(res instanceof TLRPC.TL_messages_stickerSet)) {
                return;
            }
            final TLRPC.TL_messages_stickerSet set = (TLRPC.TL_messages_stickerSet) res;
            if (set.set == null || !STICKER_PACK.equalsIgnoreCase(set.set.short_name)
                    || set.documents == null || set.documents.isEmpty()) {
                return;
            }
            final ArrayList<TLRPC.Document> docs = new ArrayList<>(set.documents);
            final ArrayList<TL_stars.TL_starGift> clones;
            synchronized (LOCK) {
                packDocs[account] = docs;
                clones = new ArrayList<>(injectedClones[account]);
            }
            for (TL_stars.TL_starGift clone : clones) {
                final Spec spec = SPEC_BY_ID.get(clone.id);
                if (spec != null && spec.bundledAsset == null) {
                    final TLRPC.Document sticker = stickerFor(account, spec.stickerNumber, clone.sticker);
                    if (sticker != null) {
                        clone.sticker = sticker;
                    }
                }
            }
            // Витрина перечитает каталог и покажет настоящие анимации.
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.starGiftsLoaded);
        }));
    }
}
