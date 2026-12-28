package org.telegram.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;
import android.content.Context;
import android.os.Bundle;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.EditText;
import android.widget.TextView;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.PengramAntiCrash;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.MediaController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.PengramConfig;
import org.telegram.messenger.PengramLyrics;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.PengramHistory;
import org.telegram.messenger.PengramTextStyle;
import org.telegram.messenger.PengramVoiceChanger;
import org.telegram.messenger.PengramVoiceSelfPreview;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextCheckCell2;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.IconBackgroundColors;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.SwipeGestureSettingsView;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Cells.TextDetailCell;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.PengramMessageIslandView;
import org.telegram.ui.Components.PengramPenguinView;
import androidx.recyclerview.widget.LinearLayoutManager;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import java.util.ArrayList;

/**
 * Экран Pengram «ИИ»: автоответчик, сервисы, роли и пресеты.
 */
public class PengramAiActivity extends PengramSectionActivity {

    public PengramAiActivity(int section) {
        super(section);
    }

    public PengramAiActivity(int section, int highlightRes) {
        super(section, highlightRes);
    }

    public PengramAiActivity(int section, int highlightRes, int groupRes) {
        super(section, highlightRes, groupRes);
    }

    private boolean aiServicesExpanded;
    private boolean aiRolesExpanded;
    private boolean aiAutoAdvancedExpanded;
    private FrameLayout aiOverviewContainer;
    private LinearLayout aiOverviewCard;
    private TextView aiOverviewService;
    private TextView aiOverviewRole;
    private TextView aiOverviewStatus;
    private TextView aiOverviewDetail;

    @Override
    protected void fillSection(ArrayList<UItem> items) {
        switch (section) {
            case PengramSettingsActivity.SECTION_AI: fillAI(items); break;
            default: break;
        }
    }

    @Override
    protected boolean onSectionRange(UItem item, View view) {
        if (onAIClick(item)) {
            return true;
        }
        return false;
    }

    @Override
    protected int onSectionSwitch(UItem item) {
        return 0;
    }

    /** One theme-aware overview in place of two tall, competing status cards. */
    private void addAIOverview(ArrayList<UItem> items, int watched) {
        if (getContext() == null) return;
        if (aiOverviewCard == null) {
            final Context context = getContext();
            aiOverviewContainer = new FrameLayout(context);
            aiOverviewCard = new LinearLayout(context);
            aiOverviewCard.setOrientation(LinearLayout.VERTICAL);
            aiOverviewCard.setPadding(dp(20), dp(18), dp(20), dp(18));
            aiOverviewContainer.addView(aiOverviewCard, LayoutHelper.createFrame(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP, 16, 10, 16, 4));
            final TextView eyebrow = new TextView(context);
            eyebrow.setText(getString(R.string.PengramAICurrentLabel));
            eyebrow.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            eyebrow.setTypeface(AndroidUtilities.bold());
            eyebrow.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()));
            aiOverviewCard.addView(eyebrow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            aiOverviewService = new TextView(context);
            aiOverviewService.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
            aiOverviewService.setTypeface(AndroidUtilities.bold());
            aiOverviewService.setSingleLine(true);
            aiOverviewService.setEllipsize(TextUtils.TruncateAt.END);
            aiOverviewCard.addView(aiOverviewService, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 7, 0, 0));
            aiOverviewRole = new TextView(context);
            aiOverviewRole.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            aiOverviewRole.setSingleLine(true);
            aiOverviewRole.setEllipsize(TextUtils.TruncateAt.END);
            aiOverviewCard.addView(aiOverviewRole, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));
            final View divider = new View(context);
            divider.setBackgroundColor(Theme.multAlpha(
                    Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()), 0.16f));
            aiOverviewCard.addView(divider, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, 1, 0, 16, 0, 14));
            aiOverviewStatus = new TextView(context);
            aiOverviewStatus.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            aiOverviewStatus.setTypeface(AndroidUtilities.bold());
            aiOverviewCard.addView(aiOverviewStatus, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            aiOverviewDetail = new TextView(context);
            aiOverviewDetail.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            aiOverviewDetail.setMaxLines(3);
            aiOverviewDetail.setEllipsize(TextUtils.TruncateAt.END);
            aiOverviewCard.addView(aiOverviewDetail, LayoutHelper.createLinear(
                    LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        }
        final int accent = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider());
        aiOverviewCard.setBackground(Theme.createRoundRectDrawable(dp(18), Theme.multAlpha(accent, 0.10f)));
        aiOverviewService.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        aiOverviewRole.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider()));
        aiOverviewDetail.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider()));
        final org.telegram.messenger.PengramAI.Service service = org.telegram.messenger.PengramAI.active();
        final org.telegram.messenger.PengramAIRoles.Role role = org.telegram.messenger.PengramAIRoles.active();
        aiOverviewService.setText(service == null ? getString(R.string.PengramAIEmptyValue) : service.title);
        aiOverviewRole.setText(getString(R.string.PengramAIRoles) + " · " + role.title);
        final boolean on = org.telegram.messenger.PengramAIAutoReply.enabled();
        aiOverviewStatus.setTextColor(on ? accent : Theme.getColor(
                Theme.key_windowBackgroundWhiteGrayText2, getResourceProvider()));
        aiOverviewStatus.setText(getString(R.string.PengramAIAutoWatched) + watched + " · " +
                getString(on ? R.string.PengramAIAutoEnabledShort : R.string.PengramAIAutoDisabledShort));
        aiOverviewDetail.setText(!on ? getString(R.string.PengramAIAutoOff)
                : !org.telegram.messenger.PengramAIAutoReply.canUseService() ? getString(R.string.PengramAIAutoStatusService)
                : TextUtils.isEmpty(org.telegram.messenger.PengramAIAutoReply.style()) ? getString(R.string.PengramAIAutoStatusStyle)
                : watched == 0 ? getString(R.string.PengramAIAutoStatusEmpty)
                : org.telegram.messenger.PengramAIAutoReply.quietNow() ? getString(R.string.PengramAIAutoStatusQuiet)
                : getString(R.string.PengramAIAutoStatusReady));
        items.add(UItem.asCustom(aiOverviewContainer));
    }

    private String aiAutoState(long did) {
        switch (org.telegram.messenger.PengramAIAutoReply.state(currentAccount, did)) {
            case "waiting": return getString(R.string.PengramAIAutoStateWaiting);
            case "request": return getString(R.string.PengramAIAutoStateRequest);
            case "sent": return getString(R.string.PengramAIAutoStateSent);
            case "paused": return getString(R.string.PengramAIAutoStatePaused);
            case "cooldown": return getString(R.string.PengramAIAutoStateCooldown);
            case "error": return getString(R.string.PengramAIAutoStateError);
            case "manual": return getString(R.string.PengramAIAutoStateManual);
            default: return getString(R.string.PengramAIAutoStateReady);
        }
    }

    /** Экран «Нейросети»: свои сервисы вместо встроенных, роли и вид ответа */
    private void fillAI(ArrayList<UItem> items) {
        final java.util.List<org.telegram.messenger.PengramAI.Service> services = org.telegram.messenger.PengramAI.services();
        final String activeId = org.telegram.messenger.PengramAI.activeId();

        addAIOverview(items, org.telegram.messenger.PengramAIAutoReply.rules(currentAccount).size());
        items.add(UItem.asButton(BTN_AI_AUTO_JUMP, R.drawable.msg_message,
                getString(R.string.PengramAIAutoJump)));
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramAISetupHeader)));
        items.add(UItem.asButton(BTN_AI_SERVICES_EXPAND, R.drawable.msg_bot,
                getString(R.string.PengramAIServices), getString(R.string.PengramAIConfiguredCount) + ": " + services.size()));
        if (aiServicesExpanded || services.isEmpty()) {
            if (services.isEmpty()) {
                items.add(UItem.asShadow(getString(R.string.PengramAIServicesEmpty)));
            } else {
                for (int i = 0; i < services.size(); i++) {
                    final org.telegram.messenger.PengramAI.Service service = services.get(i);
                    final boolean active = TextUtils.equals(service.id, activeId)
                            || (activeId == null && i == 0);
                    items.add(UItem.asRadio(BTN_AI_SERVICE_BASE + i, service.title).setChecked(active));
                }
            }
            final org.telegram.messenger.PengramAI.Service selectedService = org.telegram.messenger.PengramAI.active();
            if (selectedService != null) items.add(UItem.asShadow(selectedService.summary()));
            if (!services.isEmpty()) {
                items.add(UItem.asButton(BTN_AI_EDIT_SERVICE, R.drawable.msg_edit, getString(R.string.PengramAIEditService)));
            }
            items.add(UItem.asButton(BTN_AI_ADD_SERVICE, R.drawable.msg_add, getString(R.string.PengramAIAddService)));
            items.add(UItem.asShadow(getString(R.string.PengramAIServicesInfo)));
        }

        final java.util.List<org.telegram.messenger.PengramAIRoles.Role> roles = org.telegram.messenger.PengramAIRoles.all();
        final String activeRole = org.telegram.messenger.PengramAIRoles.activeId();
        final org.telegram.messenger.PengramAIRoles.Role chosenRole = org.telegram.messenger.PengramAIRoles.active();
        items.add(UItem.asButton(BTN_AI_ROLES_EXPAND, R.drawable.msg_theme,
                getString(R.string.PengramAIRoles), chosenRole.title));
        if (aiRolesExpanded) {
            for (int i = 0; i < roles.size(); i++) {
                final org.telegram.messenger.PengramAIRoles.Role role = roles.get(i);
                items.add(UItem.asRadio(BTN_AI_ROLE_BASE + i, role.title, null)
                        .setChecked(TextUtils.equals(role.id, activeRole)));
            }
            final String selectedPrompt = chosenRole.prompt.replace('\n', ' ');
            items.add(UItem.asShadow(selectedPrompt.length() > 140 ? selectedPrompt.substring(0, 140) + "…" : selectedPrompt));
            if (!chosenRole.builtin) {
                items.add(UItem.asButton(BTN_AI_EDIT_ROLE, R.drawable.msg_edit, getString(R.string.PengramAIEditRole)));
            }
            items.add(UItem.asButton(BTN_AI_ADD_ROLE, R.drawable.msg_add, getString(R.string.PengramAIAddRole)));
            items.add(UItem.asShadow(getString(R.string.PengramAIRolesInfo)));
        }
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramAIAnswer)));
        items.add(tgCheckInfo(BTN_AI_STREAM, getString(R.string.PengramAIStream), getString(R.string.PengramAIStreamInfo),
                org.telegram.messenger.PengramAI::isStream,
                () -> org.telegram.messenger.PengramAI.toggle(org.telegram.messenger.PengramAI.KEY_STREAM, true)));
        items.add(tgCheckInfo(BTN_AI_ONLY_ANSWER, getString(R.string.PengramAIOnlyAnswer), getString(R.string.PengramAIOnlyAnswerInfo),
                org.telegram.messenger.PengramAI::isOnlyAnswer,
                () -> org.telegram.messenger.PengramAI.toggle(org.telegram.messenger.PengramAI.KEY_ONLY_ANSWER, false)));
        items.add(tgCheckInfo(BTN_AI_AS_QUOTE, getString(R.string.PengramAIAsQuote), getString(R.string.PengramAIAsQuoteInfo),
                org.telegram.messenger.PengramAI::isAsQuote,
                () -> org.telegram.messenger.PengramAI.toggle(org.telegram.messenger.PengramAI.KEY_AS_QUOTE, false)));
        items.add(tgCheckInfo(BTN_AI_HISTORY, getString(R.string.PengramAIHistory), getString(R.string.PengramAIHistoryInfo),
                org.telegram.messenger.PengramAI::isHistory,
                () -> org.telegram.messenger.PengramAI.toggle(org.telegram.messenger.PengramAI.KEY_HISTORY, false)));
        if (org.telegram.messenger.PengramAI.isHistory()) {
            items.add(UItem.asButton(BTN_AI_DEPTH, getString(R.string.PengramAIDepth),
                    String.valueOf(org.telegram.messenger.PengramAI.historyDepth())));
        }
        items.add(UItem.asButton(BTN_AI_MANUAL_INFO, R.drawable.msg_info,
                getString(R.string.PengramAIMoreInfo)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asHeader(getString(R.string.PengramAIAutoHeader)));
        final java.util.List<org.telegram.messenger.PengramAIAutoReply.Rule> aiRules =
                org.telegram.messenger.PengramAIAutoReply.rules(currentAccount);
        items.add(UItem.asButton(BTN_AI_AUTO_MASTER, R.drawable.msg_bot,
                getString(R.string.PengramAIAutoMaster), getString(org.telegram.messenger.PengramAIAutoReply.enabled()
                        ? R.string.PengramAIAutoEnabledShort : R.string.PengramAIAutoDisabledShort)));
        items.add(tgCheckInfo(BTN_AI_AUTO_CONTEXT, getString(R.string.PengramAIAutoContext),
                getString(R.string.PengramAIAutoContextBrief),
                org.telegram.messenger.PengramAIAutoReply::contextEnabled,
                () -> org.telegram.messenger.PengramAIAutoReply.setContextEnabled(
                        !org.telegram.messenger.PengramAIAutoReply.contextEnabled())));
        if (org.telegram.messenger.PengramAIAutoReply.contextEnabled()) {
            items.add(UItem.asButton(BTN_AI_AUTO_CONTEXT_LIMIT, getString(R.string.PengramAIAutoContextLimit),
                    String.valueOf(org.telegram.messenger.PengramAIAutoReply.contextLimit())));
        }
        final String autoStyle = org.telegram.messenger.PengramAIAutoReply.style();
        items.add(UItem.asButton(BTN_AI_AUTO_STYLE, R.drawable.msg_edit,
                getString(R.string.PengramAIAutoStyle), TextUtils.isEmpty(autoStyle)
                        ? getString(R.string.PengramAIAutoNoStyle)
                        : autoStyle.length() > 40 ? autoStyle.substring(0, 40) + "…" : autoStyle));
        items.add(UItem.asButton(BTN_AI_AUTO_ADVANCED, R.drawable.msg_settings,
                getString(R.string.PengramAIAutoAdvanced), getString(aiAutoAdvancedExpanded
                        ? R.string.PengramAICollapse : R.string.PengramAIExpand)));
        if (aiAutoAdvancedExpanded) {
            items.add(UItem.asButton(BTN_AI_AUTO_QUIET, getString(R.string.PengramAIAutoQuiet),
                    org.telegram.messenger.PengramAIAutoReply.quietStart() + ":00–" +
                            org.telegram.messenger.PengramAIAutoReply.quietEnd() + ":00"));
            items.add(UItem.asButton(BTN_AI_AUTO_COOLDOWN, getString(R.string.PengramAIAutoCooldown),
                    org.telegram.messenger.PengramAIAutoReply.cooldownMinutes() + " " + getString(R.string.PengramAIAutoMinutes)));
            items.add(UItem.asHeader(getString(R.string.PengramAIAutoSpamHeader)));
            items.add(UItem.asButton(BTN_AI_AUTO_SPAM_COUNT, getString(R.string.PengramAIAutoSpamCount),
                    String.valueOf(org.telegram.messenger.PengramAIAutoReply.spamThreshold())));
            items.add(UItem.asButton(BTN_AI_AUTO_SPAM_PAUSE, getString(R.string.PengramAIAutoSpamPause),
                    org.telegram.messenger.PengramAIAutoReply.spamPauseMinutes() + " " + getString(R.string.PengramAIAutoMinutes)));
            items.add(UItem.asShadow(getString(R.string.PengramAIAutoSpamInfo)));
        }
        items.add(UItem.asShadow(null));
        items.add(UItem.asHeader(getString(R.string.PengramAIAutoWatching)));
        items.add(UItem.asButton(BTN_AI_AUTO_ADD, R.drawable.msg_add, getString(R.string.PengramAIAutoAdd)));
        if (aiRules.isEmpty()) {
            items.add(UItem.asShadow(getString(R.string.PengramAIAutoNoChats)));
        }
        for (int i = 0; i < aiRules.size() && i < 100; ++i) {
            final org.telegram.messenger.PengramAIAutoReply.Rule rule = aiRules.get(i);
            final String name = aiChatName(rule.dialogId);
            items.add(UItem.asButton(BTN_AI_AUTO_RULE_BASE + i, R.drawable.msg_message,
                    name.length() > 28 ? name.substring(0, 28) + "…" : name,
                    (rule.dialogId < 0 ? getString(R.string.PengramAIAutoGroup) : getString(R.string.PengramAIAutoPrivate))
                            + " · " + rule.minSeconds + "–" + rule.maxSeconds + getString(R.string.PengramAIAutoSeconds)));
            final String state = aiAutoState(rule.dialogId);
            if (!"idle".equals(org.telegram.messenger.PengramAIAutoReply.state(currentAccount, rule.dialogId))) {
                items.add(UItem.asShadow(getString(R.string.PengramAIAutoLastEvent) + state));
            }
        }
        items.add(UItem.asButton(BTN_AI_AUTO_REFRESH, R.drawable.msg_retry,
                getString(R.string.PengramAIAutoRefresh)));
        items.add(UItem.asButton(BTN_AI_AUTO_INFO, R.drawable.msg_info,
                getString(R.string.PengramAIAutoMoreInfo)));
        items.add(UItem.asShadow(null));

        items.add(UItem.asButton(BTN_AI_RESET, R.drawable.msg_reset, getString(R.string.PengramAIReset)).red());
        items.add(UItem.asShadow(getString(R.string.PengramAIResetInfo)));
    }

    private String aiChatName(long did) {
        if (did < 0) {
            final TLRPC.Chat chat = getMessagesController().getChat(-did);
            return chat == null || TextUtils.isEmpty(chat.title) ? String.valueOf(did) : chat.title;
        }
        final TLRPC.User user = getMessagesController().getUser(did);
        return user == null ? String.valueOf(did) : UserObject.getUserName(user);
    }

    private void showAIAutoStyleDialog() {
        if (getContext() == null) return;
        final EditTextBoldCursor field = new EditTextBoldCursor(getContext());
        field.setText(org.telegram.messenger.PengramAIAutoReply.style());
        field.setHint(getString(R.string.PengramAIAutoStyleHint));
        field.setSingleLine(false);
        field.setMaxLines(8);
        field.setMinLines(4);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        field.setPadding(dp(14), dp(12), dp(14), dp(12));
        field.setBackground(Theme.createRoundRectDrawable(dp(12), Theme.multAlpha(
                Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()), 0.06f)));
        final LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(22), dp(6), dp(22), dp(4));
        layout.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final TextView note = new TextView(getContext());
        note.setText(getString(R.string.PengramAIAutoStyleInfo));
        note.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        note.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, getResourceProvider()));
        layout.addView(note, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 12, 0, 0));
        final AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle(getString(R.string.PengramAIAutoStyle));
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.Save), (d, w) -> {
            org.telegram.messenger.PengramAIAutoReply.setStyle(field.getText().toString());
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            if (!org.telegram.messenger.PengramAIAutoReply.enabled()
                    && !TextUtils.isEmpty(org.telegram.messenger.PengramAIAutoReply.style())
                    && org.telegram.messenger.PengramAIAutoReply.canUseService()
                    && !org.telegram.messenger.PengramAIAutoReply.rules(currentAccount).isEmpty()) {
                AndroidUtilities.runOnUIThread(this::promptEnableAutoReply, 180);
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private void showAIAutoPicker() {
        final Bundle args = new Bundle();
        args.putBoolean("onlySelect", true);
        args.putBoolean("canSelectTopics", false);
        args.putInt("dialogsType", DialogsActivity.DIALOGS_TYPE_FORWARD);
        args.putBoolean("allowSwitchAccount", false);
        final DialogsActivity picker = new DialogsActivity(args);
        picker.setCurrentAccount(currentAccount);
        picker.setDelegate((fragment, dids, message, param, notify, scheduleDate, scheduleRepeatPeriod, topicsFragment) -> {
            if (dids == null || dids.isEmpty()) return false;
            final org.telegram.messenger.MessagesStorage.TopicKey selected = dids.get(0);
            if (selected == null) return false;
            final long did = selected.dialogId;
            final TLRPC.Chat chat = did < 0 ? getMessagesController().getChat(-did) : null;
            final TLRPC.User user = did > 0 ? getMessagesController().getUser(did) : null;
            if (did == 0 || selected.topicId != 0
                    || did == UserConfig.getInstance(currentAccount).getClientUserId()
                    || did < 0 && (chat == null || ChatObject.isChannelAndNotMegaGroup(chat)
                            || !ChatObject.canSendPlain(chat))
                    || did > 0 && (user == null || user.bot)) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error,
                        getString(R.string.PengramAIAutoUnsupportedChat)).show();
                return false;
            }
            final org.telegram.messenger.PengramAIAutoReply.Rule existing =
                    org.telegram.messenger.PengramAIAutoReply.rule(currentAccount, did);
            if (existing == null && !org.telegram.messenger.PengramAIAutoReply.put(
                    new org.telegram.messenger.PengramAIAutoReply.Rule(currentAccount, did, true, 2, 6))) {
                BulletinFactory.of(fragment).createSimpleBulletin(R.raw.error,
                        getString(R.string.PengramAIAutoSaveError)).show();
                return false;
            }
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
            fragment.finishFragment();
            AndroidUtilities.runOnUIThread(() -> {
                if (getContext() == null) return;
                BulletinFactory.of(this).createSimpleBulletin(R.raw.done,
                        getString(existing == null ? R.string.PengramAIAutoConnected
                                : R.string.PengramAIAutoAlreadyConnected)).show();
                if (!org.telegram.messenger.PengramAIAutoReply.enabled()) {
                    AndroidUtilities.runOnUIThread(this::promptEnableAutoReply, 900);
                }
            }, 280);
            return true;
        });
        presentFragment(picker);
    }

    private void showAIAutoRuleDialog(org.telegram.messenger.PengramAIAutoReply.Rule rule) {
        if (getContext() == null) return;
        final LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(22), dp(4), dp(22), dp(8));
        final TextView label = new TextView(getContext());
        label.setText(getString(R.string.PengramAIAutoRangeInfo));
        label.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, getResourceProvider()));
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        layout.addView(label, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        final EditTextBoldCursor min = aiField(getContext(), getString(R.string.PengramAIAutoMin),
                String.valueOf(rule.minSeconds), layout);
        final EditTextBoldCursor max = aiField(getContext(), getString(R.string.PengramAIAutoMax),
                String.valueOf(rule.maxSeconds), layout);
        min.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        max.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        final AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle(aiChatName(rule.dialogId));
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.PengramAIAutoEnableChat), (d, w) -> {
            try {
                final int from = Integer.parseInt(min.getText().toString().trim());
                final int to = Integer.parseInt(max.getText().toString().trim());
                if (from < 1 || from > to || to > 600) throw new NumberFormatException();
                if (!org.telegram.messenger.PengramAIAutoReply.put(new org.telegram.messenger.PengramAIAutoReply.Rule(
                        rule.account, rule.dialogId, true, from, to))) {
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                            getString(R.string.PengramAIAutoSaveError)).show();
                    return;
                }
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                if (!org.telegram.messenger.PengramAIAutoReply.enabled())
                    AndroidUtilities.runOnUIThread(this::promptEnableAutoReply, 180);
            } catch (NumberFormatException error) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                        getString(R.string.PengramAIAutoRangeError)).show();
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        builder.setNeutralButton(getString(R.string.PengramAIAutoRemove), (d, w) -> {
            if (!org.telegram.messenger.PengramAIAutoReply.put(new org.telegram.messenger.PengramAIAutoReply.Rule(
                    rule.account, rule.dialogId, false, rule.minSeconds, rule.maxSeconds))) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                        getString(R.string.PengramAIAutoSaveError)).show();
                return;
            }
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
        showDialog(builder.create());
    }

    /** список заготовок: выбрал шлюз — остались только ключ и модель */
    private void showAIPresets() {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final CharSequence[] titles = new CharSequence[org.telegram.messenger.PengramAI.PRESETS.length + 1];
        for (int i = 0; i < org.telegram.messenger.PengramAI.PRESETS.length; i++) {
            titles[i] = org.telegram.messenger.PengramAI.PRESETS[i].title;
        }
        titles[titles.length - 1] = getString(R.string.PengramAIManual);
        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(getString(R.string.PengramAIAddService));
        builder.setItems(titles, (d, which) -> {
            if (which >= org.telegram.messenger.PengramAI.PRESETS.length) {
                showAIServiceDialog(null);
                return;
            }
            final org.telegram.messenger.PengramAI.Preset preset = org.telegram.messenger.PengramAI.PRESETS[which];
            showAIServiceDialog(new org.telegram.messenger.PengramAI.Service(null, preset.title,
                    preset.baseUrl, preset.model, ""));
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private EditTextBoldCursor aiField(Context context, CharSequence hint, String value, LinearLayout parent) {
        final EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        field.setSingleLine(true);
        field.setHint(hint);
        field.setText(value == null ? "" : value);
        field.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        field.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        field.setCursorColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        field.setBackgroundDrawable(null);
        final TextView label = new TextView(context);
        label.setText(hint);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        label.setTypeface(AndroidUtilities.bold());
        label.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText, getResourceProvider()));
        parent.addView(label, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT,
                0, 12, 0, 5));
        field.setPadding(dp(12), dp(10), dp(12), dp(10));
        field.setBackground(Theme.createRoundRectDrawable(dp(10), Theme.multAlpha(
                Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()), 0.06f)));
        parent.addView(field, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return field;
    }

    /** добавление и правка сервиса: адрес, модель, ключ */
    private void showAIServiceDialog(org.telegram.messenger.PengramAI.Service source) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final boolean editing = source != null && !TextUtils.isEmpty(source.id);
        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(22), dp(4), dp(22), dp(4));
        final EditTextBoldCursor title = aiField(context, getString(R.string.PengramAIFieldTitle),
                source == null ? "" : source.title, layout);
        final EditTextBoldCursor url = aiField(context, getString(R.string.PengramAIFieldUrl),
                source == null ? "https://" : source.baseUrl, layout);
        final EditTextBoldCursor model = aiField(context, getString(R.string.PengramAIFieldModel),
                source == null ? "" : source.model, layout);
        final EditTextBoldCursor key = aiField(context, getString(R.string.PengramAIFieldKey),
                source == null ? "" : source.apiKey, layout);
        key.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSelection(key.length());

        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(getString(editing ? R.string.PengramAIEditService : R.string.PengramAIAddService));
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.Save), (d, w) -> {
            final org.telegram.messenger.PengramAI.Service service = new org.telegram.messenger.PengramAI.Service(
                    source == null ? null : source.id,
                    TextUtils.isEmpty(title.getText()) ? getString(R.string.PengramSectionAI).toString() : title.getText().toString().trim(),
                    url.getText().toString().trim(),
                    model.getText().toString().trim(),
                    key.getText().toString().trim());
            if (!service.isReady()) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.PengramAIEndpointInvalid)).show();
                return;
            }
            org.telegram.messenger.PengramAI.put(service);
            org.telegram.messenger.PengramAI.setActive(service.id);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
            checkAIService(service);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        if (editing) {
            builder.setNeutralButton(getString(R.string.Delete), (d, w) -> {
                org.telegram.messenger.PengramAI.remove(source.id);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
        }
        showDialog(builder.create());
    }

    /** живая проверка: сервис отвечает — значит адрес, модель и ключ сошлись */
    private void checkAIService(org.telegram.messenger.PengramAI.Service service) {
        BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.PengramAIChecking)).show();
        org.telegram.messenger.PengramAIClient.check(service, new org.telegram.messenger.PengramAIClient.Listener() {
            @Override
            public void onChunk(String text) {
            }

            @Override
            public void onDone(String text) {
                BulletinFactory.of(PengramSettingsActivity.this)
                        .createSimpleBulletin(R.raw.done, getString(R.string.PengramAICheckOk)).show();
                if (!org.telegram.messenger.PengramAIAutoReply.enabled()
                        && !TextUtils.isEmpty(org.telegram.messenger.PengramAIAutoReply.style())
                        && !org.telegram.messenger.PengramAIAutoReply.rules(currentAccount).isEmpty()) {
                    promptEnableAutoReply();
                }
            }

            @Override
            public void onError(String message) {
                BulletinFactory.of(PengramSettingsActivity.this)
                        .createSimpleBulletin(R.raw.error, message).show();
            }
        });
    }

    /** своя роль: название и то, что модель прочитает перед работой */
    private void showAIRoleDialog(org.telegram.messenger.PengramAIRoles.Role source) {
        final Context context = getContext();
        if (context == null) {
            return;
        }
        final LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(22), dp(4), dp(22), dp(4));
        final EditTextBoldCursor title = aiField(context, getString(R.string.PengramAIFieldRoleTitle),
                source == null ? "" : source.title, layout);
        final EditTextBoldCursor prompt = aiField(context, getString(R.string.PengramAIFieldPrompt),
                source == null ? "" : source.prompt, layout);
        prompt.setSingleLine(false);
        prompt.setMaxLines(10);

        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(getString(source == null ? R.string.PengramAIAddRole : R.string.PengramAIEditRole));
        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.Save), (d, w) -> {
            final String name = title.getText().toString().trim();
            final String text = prompt.getText().toString().trim();
            if (TextUtils.isEmpty(name) || TextUtils.isEmpty(text)) {
                BulletinFactory.of(this).createSimpleBulletin(R.raw.error, getString(R.string.PengramAIFieldsNeeded)).show();
                return;
            }
            final org.telegram.messenger.PengramAIRoles.Role role =
                    new org.telegram.messenger.PengramAIRoles.Role(source == null ? null : source.id, name, text, false);
            org.telegram.messenger.PengramAIRoles.put(role);
            org.telegram.messenger.PengramAIRoles.setActive(role.id);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        if (source != null && !source.builtin) {
            builder.setNeutralButton(getString(R.string.Delete), (d, w) -> {
                org.telegram.messenger.PengramAIRoles.remove(source.id);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            });
        }
        showDialog(builder.create());
    }

    private void showOriginalNamePicker() {
        showChoicePicker(getString(R.string.PengramOriginalName), new CharSequence[]{
                getString(R.string.PengramOriginalNameOff),
                getString(R.string.PengramOriginalNameTap),
                getString(R.string.PengramOriginalNameSwipe),
                getString(R.string.PengramOriginalNameBoth)
        }, org.telegram.messenger.PengramOriginalName.mode(), value -> {
            org.telegram.messenger.PengramOriginalName.setMode(value);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
    }

    private void promptEnableAutoReply() {
        if (getContext() == null || org.telegram.messenger.PengramAIAutoReply.enabled()) return;
        if (TextUtils.isEmpty(org.telegram.messenger.PengramAIAutoReply.style())
                || !org.telegram.messenger.PengramAIAutoReply.canUseService()) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info,
                    getString(R.string.PengramAIAutoNeedsSetup)).show();
            if (TextUtils.isEmpty(org.telegram.messenger.PengramAIAutoReply.style())) showAIAutoStyleDialog();
            return;
        }
        final AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
        builder.setTitle(getString(R.string.PengramAIAutoMaster));
        builder.setMessage(getString(R.string.PengramAIAutoWarning));
        builder.setPositiveButton(getString(R.string.PengramAIAutoEnable), (d, w) -> {
            org.telegram.messenger.PengramAIAutoReply.setEnabled(true);
            if (listView != null && listView.adapter != null) listView.adapter.update(true);
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    /** нажатия в разделе «Нейросети»; true — обработали */
    private boolean onAIClick(UItem item) {
        if (item.id >= BTN_AI_AUTO_RULE_BASE && item.id < BTN_AI_AUTO_RULE_BASE + 100) {
            final java.util.List<org.telegram.messenger.PengramAIAutoReply.Rule> rules =
                    org.telegram.messenger.PengramAIAutoReply.rules(currentAccount);
            final int index = item.id - BTN_AI_AUTO_RULE_BASE;
            if (index < rules.size()) showAIAutoRuleDialog(rules.get(index));
            return true;
        }
        if (item.id >= BTN_AI_SERVICE_BASE && item.id < BTN_AI_SERVICE_BASE + 100) {
            final java.util.List<org.telegram.messenger.PengramAI.Service> services = org.telegram.messenger.PengramAI.services();
            final int index = item.id - BTN_AI_SERVICE_BASE;
            if (index < services.size()) {
                final org.telegram.messenger.PengramAI.Service service = services.get(index);
                org.telegram.messenger.PengramAI.setActive(service.id);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            }
            return true;
        }
        if (item.id >= BTN_AI_ROLE_BASE && item.id < BTN_AI_ROLE_BASE + 100) {
            final java.util.List<org.telegram.messenger.PengramAIRoles.Role> roles = org.telegram.messenger.PengramAIRoles.all();
            final int index = item.id - BTN_AI_ROLE_BASE;
            if (index < roles.size()) {
                final org.telegram.messenger.PengramAIRoles.Role role = roles.get(index);
                org.telegram.messenger.PengramAIRoles.setActive(role.id);
                if (listView != null && listView.adapter != null) {
                    listView.adapter.update(true);
                }
            }
            return true;
        }
        switch (item.id) {
            case BTN_AI_AUTO_MASTER: {
                if (org.telegram.messenger.PengramAIAutoReply.enabled()) {
                    org.telegram.messenger.PengramAIAutoReply.setEnabled(false);
                } else {
                    promptEnableAutoReply();
                }
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return true;
            }
            case BTN_AI_SERVICES_EXPAND:
                aiServicesExpanded = !aiServicesExpanded;
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return true;
            case BTN_AI_ROLES_EXPAND:
                aiRolesExpanded = !aiRolesExpanded;
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return true;
            case BTN_AI_AUTO_ADVANCED:
                aiAutoAdvancedExpanded = !aiAutoAdvancedExpanded;
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return true;
            case BTN_AI_MANUAL_INFO:
            case BTN_AI_AUTO_INFO: {
                if (getContext() != null) {
                    final AlertDialog.Builder info = new AlertDialog.Builder(getContext());
                    info.setTitle(getString(item.id == BTN_AI_MANUAL_INFO
                            ? R.string.PengramAIAnswer : R.string.PengramAIAutoHeader));
                    info.setMessage(getString(item.id == BTN_AI_MANUAL_INFO
                            ? R.string.PengramAIAnswerInfo : R.string.PengramAIAutoInfo));
                    info.setPositiveButton(getString(R.string.OK), null);
                    showDialog(info.create());
                }
                return true;
            }
            case BTN_AI_AUTO_REFRESH:
                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                return true;
            case BTN_AI_AUTO_JUMP:
                pengramJumpTo(R.string.PengramAIAutoWatching);
                return true;
            case BTN_AI_AUTO_STYLE:
                showAIAutoStyleDialog();
                return true;
            case BTN_AI_AUTO_ADD:
                showAIAutoPicker();
                return true;
            case BTN_AI_AUTO_QUIET:
                showTextDialog(getString(R.string.PengramAIAutoQuiet),
                        org.telegram.messenger.PengramAIAutoReply.quietStart() + "-" +
                        org.telegram.messenger.PengramAIAutoReply.quietEnd(), "23-8", value -> {
                            try {
                                final String[] parts = value.trim().split("-");
                                final int from = Integer.parseInt(parts[0]);
                                final int to = Integer.parseInt(parts[1]);
                                if (from < 0 || from > 23 || to < 0 || to > 23) throw new NumberFormatException();
                                org.telegram.messenger.PengramAIAutoReply.setQuietHours(from, to);
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            } catch (Exception ignore) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                                        getString(R.string.PengramAIAutoQuietError)).show();
                            }
                        });
                return true;
            case BTN_AI_AUTO_COOLDOWN:
                showTextDialog(getString(R.string.PengramAIAutoCooldown),
                        String.valueOf(org.telegram.messenger.PengramAIAutoReply.cooldownMinutes()), "0", value -> {
                            try {
                                org.telegram.messenger.PengramAIAutoReply.setCooldownMinutes(Integer.parseInt(value.trim()));
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            } catch (NumberFormatException ignore) {}
                        });
                return true;
            case BTN_AI_AUTO_CONTEXT_LIMIT:
                showTextDialog(getString(R.string.PengramAIAutoContextLimit),
                        String.valueOf(org.telegram.messenger.PengramAIAutoReply.contextLimit()), "3", value -> {
                            try {
                                final int count = Integer.parseInt(value.trim());
                                if (count < 1 || count > org.telegram.messenger.PengramAIAutoReply.MAX_CONTEXT_LINES)
                                    throw new NumberFormatException();
                                org.telegram.messenger.PengramAIAutoReply.setContextLimit(count);
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            } catch (NumberFormatException error) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                                        getString(R.string.PengramAIAutoContextLimitError)).show();
                            }
                        });
                return true;
            case BTN_AI_AUTO_SPAM_COUNT:
                showTextDialog(getString(R.string.PengramAIAutoSpamCount),
                        String.valueOf(org.telegram.messenger.PengramAIAutoReply.spamThreshold()), "3", value -> {
                            try {
                                final int count = Integer.parseInt(value.trim());
                                if (count < 1 || count > 20) throw new NumberFormatException();
                                org.telegram.messenger.PengramAIAutoReply.setSpamThreshold(count);
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            } catch (NumberFormatException error) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                                        getString(R.string.PengramAIAutoSpamCountError)).show();
                            }
                        });
                return true;
            case BTN_AI_AUTO_SPAM_PAUSE:
                showTextDialog(getString(R.string.PengramAIAutoSpamPause),
                        String.valueOf(org.telegram.messenger.PengramAIAutoReply.spamPauseMinutes()), "15", value -> {
                            try {
                                final int minutes = Integer.parseInt(value.trim());
                                if (minutes < 1 || minutes > 1440) throw new NumberFormatException();
                                org.telegram.messenger.PengramAIAutoReply.setSpamPauseMinutes(minutes);
                                if (listView != null && listView.adapter != null) listView.adapter.update(true);
                            } catch (NumberFormatException error) {
                                BulletinFactory.of(this).createSimpleBulletin(R.raw.error,
                                        getString(R.string.PengramAIAutoSpamPauseError)).show();
                            }
                        });
                return true;
            case BTN_AI_EDIT_SERVICE:
                showAIServiceDialog(org.telegram.messenger.PengramAI.active());
                return true;
            case BTN_AI_EDIT_ROLE:
                final org.telegram.messenger.PengramAIRoles.Role editingRole = org.telegram.messenger.PengramAIRoles.active();
                if (!editingRole.builtin) {
                    showAIRoleDialog(editingRole);
                }
                return true;
            case BTN_AI_ADD_SERVICE:
                showAIPresets();
                return true;
            case BTN_AI_ADD_ROLE:
                showAIRoleDialog(null);
                return true;
            case BTN_AI_DEPTH: {
                showTextDialog(getString(R.string.PengramAIDepth),
                        String.valueOf(org.telegram.messenger.PengramAI.historyDepth()), "10", value -> {
                            try {
                                org.telegram.messenger.PengramAI.setHistoryDepth(Integer.parseInt(value.trim()));
                            } catch (Throwable ignore) {
                            }
                            if (listView != null && listView.adapter != null) {
                                listView.adapter.update(true);
                            }
                        });
                return true;
            }
            case BTN_AI_RESET: {
                final AlertDialog.Builder builder = new AlertDialog.Builder(getContext());
                builder.setTitle(getString(R.string.PengramAIReset));
                builder.setMessage(getString(R.string.PengramAIResetInfo));
                builder.setPositiveButton(getString(R.string.Delete), (d, w) -> {
                    org.telegram.messenger.PengramAI.resetAll();
                    if (listView != null && listView.adapter != null) {
                        listView.adapter.update(true);
                    }
                });
                builder.setNegativeButton(getString(R.string.Cancel), null);
                showDialog(builder.create());
                return true;
            }
            case BTN_SECTION_LYRICS:
                presentFragment(PengramSettingsActivity.fragmentForSection(PengramSettingsActivity.SECTION_LYRICS));
                return true;
            case BTN_SECTION_AI:
                presentFragment(PengramSettingsActivity.fragmentForSection(PengramSettingsActivity.SECTION_AI));
                return true;
            case BTN_ORIGINAL_NAME:
                showOriginalNamePicker();
                return true;
        }
        return false;
    }

}