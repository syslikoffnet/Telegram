package org.telegram.ui.Components;
import org.telegram.tlgen.*;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.text.TextPaint;
import android.view.View;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ImageReceiver;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;

/**
 * Pengram: живой кусочек списка чатов для настроек.
 * Показывает ровно то, что получится: форму миниатюры, имя, строку сообщения,
 * время и счётчик непрочитанных — чтобы выбирать глазами, а не наугад.
 */
public class PengramDialogPreviewView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint namePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint datePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF previewAvatarRect = new RectF();
    private final Path previewShapePath = new Path();

    private final ImageReceiver avatarReceiver = new ImageReceiver(this);
    private final AvatarDrawable avatarDrawable = new AvatarDrawable();
    private final AvatarDrawable secondDrawable = new AvatarDrawable();

    private String selfName;

    /**
     * Мини-аватарка отправителя второго (группового) ряда: отдельный
     * ImageReceiver, чтобы превью показывало то же, что список чатов —
     * позицию выбирают в «Список чатов и жесты», а здесь её должно быть видно.
     */
    private final ImageReceiver senderAvatarReceiver = new ImageReceiver(this);
    private final AvatarDrawable senderAvatarDrawable = new AvatarDrawable();

    public PengramDialogPreviewView(Context context) {
        super(context);
        namePaint.setTextSize(dp(16));
        namePaint.setTypeface(AndroidUtilities.bold());
        textPaint.setTextSize(dp(15));
        datePaint.setTextSize(dp(13));
        badgePaint.setTextSize(dp(12));
        badgePaint.setTypeface(AndroidUtilities.bold());
        badgePaint.setTextAlign(Paint.Align.CENTER);

        final int account = UserConfig.selectedAccount;
        final TLGen_User user = UserConfig.getInstance(account).getCurrentUser();
        selfName = user != null ? UserObject.getUserName(user) : getString(R.string.AppName);
        avatarDrawable.setInfo(account, user);
        avatarReceiver.setForUserOrChat(user, avatarDrawable);
        secondDrawable.setInfo(7, getString(R.string.PengramPreviewChatName), null);
        // отправитель группового чата: чужой юзер с инициалом, без сети на превью
        final TLGen_User_user sender = new TLGen_User_user();
        sender.id = 42424242L;
        sender.first_name = getString(R.string.PengramPreviewSenderName);
        senderAvatarDrawable.setInfo(424242, sender);
        senderAvatarReceiver.setForUserOrChat(sender, senderAvatarDrawable);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        avatarReceiver.onAttachedToWindow();
        senderAvatarReceiver.onAttachedToWindow();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        avatarReceiver.onDetachedFromWindow();
        senderAvatarReceiver.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(144), MeasureSpec.EXACTLY));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final int w = getMeasuredWidth();
        paint.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        canvas.drawRect(0, 0, w, getMeasuredHeight(), paint);

        drawRow(canvas, dp(8), true);
        paint.setColor(ColorUtils.setAlphaComponent(Theme.getColor(Theme.key_divider), 90));
        canvas.drawRect(dp(72), dp(76), w, dp(76) + 1, paint);
        drawRow(canvas, dp(80), false);
    }

    private void drawRow(Canvas canvas, float top, boolean self) {
        final int w = getMeasuredWidth();
        final float size = dp(54);
        final float left = dp(10);
        final int radius = PengramConfig.dialogAvatarRadius(dp(27));

        if (self) {
            avatarReceiver.setPengramAvatar(true);
            avatarReceiver.setImageCoords(left, top, size, size);
            avatarReceiver.setRoundRadius(radius);
            avatarReceiver.draw(canvas);
            PengramStatusIndicators.drawOnlineBadge(
                    canvas,
                    left + size - dp(6),
                    top + size - dp(6),
                    1f,
                    Theme.getColor(Theme.key_windowBackgroundWhite),
                    Theme.getColor(Theme.key_chats_onlineCircle)
            );
        } else {
            secondDrawable.setRoundRadius(radius);
            secondDrawable.setBounds((int) left, (int) top, (int) (left + size), (int) (top + size));
            // инициальная аватарка режется той же формой, что и настоящие фото в списке
            // (шестиугольник и прочие радиусом не показать)
            previewAvatarRect.set(left, top, left + size, top + size);
            PengramAvatarShape.buildPath(previewShapePath, previewAvatarRect, 1f);
            canvas.save();
            canvas.clipPath(previewShapePath);
            secondDrawable.draw(canvas);
            canvas.restore();
        }

        float textLeft = left + size + dp(12);
        final String rowName = self ? selfName : getString(R.string.PengramPreviewChatName);
        namePaint.setColor(Theme.getColor(Theme.key_chats_name));
        // Мини-аватарки отправителей: тот же набор позиций, что в DialogCell,
        // нарисованные поверх строк превью (второй ряд — групповой чат).
        final boolean senderOn = !self && PengramConfig.isDialogSenderAvatars();
        final int senderPos = senderOn ? PengramConfig.getDialogSenderAvatarPosition() : -1;
        final float senderSize = dp(20);
        final float nameBaseline = top + dp(21);
        final float nameWidth = Math.max(dp(30), w - textLeft - dp(60));
        final String clippedName = cut(rowName, nameWidth, namePaint);
        if (senderPos == PengramConfig.SENDER_AVATAR_BEFORE_NAME) {
            drawSenderAvatar(canvas, textLeft, nameBaseline - dp(16));
            textLeft += dp(24);
            canvas.drawText(cut(rowName, Math.max(dp(30), nameWidth - dp(24)), namePaint), textLeft, nameBaseline, namePaint);
        } else if (senderPos == PengramConfig.SENDER_AVATAR_AFTER_NAME) {
            canvas.drawText(clippedName, textLeft, nameBaseline, namePaint);
            drawSenderAvatar(canvas, textLeft + namePaint.measureText(clippedName) + dp(4), nameBaseline - dp(16));
        } else {
            canvas.drawText(clippedName, textLeft, nameBaseline, namePaint);
            if (senderPos == PengramConfig.SENDER_AVATAR_BOTTOM) {
                drawSenderAvatar(canvas, left + dp(34), top + dp(39));
            } else if (senderPos == PengramConfig.SENDER_AVATAR_TOP) {
                drawSenderAvatar(canvas, left + dp(34), top - dp(3));
            } else if (senderPos == PengramConfig.SENDER_AVATAR_INLINE) {
                drawSenderAvatar(canvas, textLeft, top + dp(26));
            }
        }

        textPaint.setColor(Theme.getColor(Theme.key_chats_message));
        canvas.drawText(cut(getString(self ? R.string.PengramPreviewIncoming : R.string.PengramPreviewEdited),
                w - textLeft - dp(60), textPaint), textLeft, top + dp(44), textPaint);

        datePaint.setColor(Theme.getColor(Theme.key_chats_date));
        final String date = self ? "19:04" : "18:52";
        final float dateX = w - dp(14) - datePaint.measureText(date);
        canvas.drawText(date, dateX, top + dp(20), datePaint);
        if (self) {
            if (PengramStatusIndicators.useCustomCheckmarks()) {
                PengramStatusIndicators.drawDialogChecks(
                        canvas, dateX - dp(21), top + dp(8), dp(18), dp(14),
                        Theme.getColor(Theme.key_chats_sentCheck),
                        Theme.getColor(Theme.key_chats_sentReadCheck),
                        true, 1f
                );
            } else if (Theme.dialogs_checkReadDrawable != null && Theme.dialogs_halfCheckDrawable != null) {
                final int chY = (int) (top + dp(9));
                final int chX = (int) (dateX - dp(21));
                Theme.dialogs_checkReadDrawable.setBounds(chX, chY,
                        chX + Theme.dialogs_checkReadDrawable.getIntrinsicWidth(),
                        chY + Theme.dialogs_checkReadDrawable.getIntrinsicHeight());
                Theme.dialogs_checkReadDrawable.draw(canvas);
                Theme.dialogs_halfCheckDrawable.setBounds(chX + dp(4), chY,
                        chX + dp(4) + Theme.dialogs_halfCheckDrawable.getIntrinsicWidth(),
                        chY + Theme.dialogs_halfCheckDrawable.getIntrinsicHeight());
                Theme.dialogs_halfCheckDrawable.draw(canvas);
            }
        }

        if (!self) {
            paint.setColor(Theme.getColor(Theme.key_chats_unreadCounter));
            final float badgeWidth = dp(22);
            rect.set(w - dp(14) - badgeWidth, top + dp(32), w - dp(14), top + dp(32) + dp(22));
            canvas.drawRoundRect(rect, dp(11), dp(11), paint);
            badgePaint.setColor(Theme.getColor(Theme.key_chats_unreadCounterText));
            canvas.drawText("3", rect.centerX(), rect.centerY() + dp(4.5f), badgePaint);
        }
    }

    private void drawSenderAvatar(Canvas canvas, float x, float y) {
        senderAvatarReceiver.setPengramAvatar(true);
        senderAvatarReceiver.setImageCoords(x, y, dp(20), dp(20));
        senderAvatarReceiver.setRoundRadius(PengramConfig.dialogAvatarRadius(dp(10)));
        senderAvatarReceiver.draw(canvas);
    }

    private String cut(String text, float maxWidth, TextPaint paint) {
        if (text == null) {
            return "";
        }
        if (paint.measureText(text) <= maxWidth) {
            return text;
        }
        int end = text.length();
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--;
        }
        return text.substring(0, end) + "…";
    }
}
