package org.telegram.ui;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import java.util.Locale;

import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.utils.settings.SharedSettings;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.utils.recorder.round.RoundVideoSession;

/** Configures round-video recording. */
public class RoundVideoSettingsActivity extends BaseFragment {
    private static final int TYPE_HEADER = 0;
    private static final int TYPE_CHECK = 1;
    private static final int TYPE_VALUE = 2;
    private static final int TYPE_INFO = 3;

    private static final int ROW_GENERAL_HEADER = 0;
    private static final int ROW_OUTPUT_RESOLUTION = 1;
    private static final int ROW_CAMERA_RESOLUTION = 2;
    private static final int ROW_FRAME_RATE = 3;
    private static final int ROW_BITRATE = 4;
    private static final int ROW_GENERAL_INFO = 5;
    private static final int ROW_CAMERA_HEADER = 6;
    private static final int ROW_DEFAULT_CAMERA = 7;
    private static final int ROW_FLASH_BRIGHTNESS = 8;
    private static final int ROW_FLASH_WARMTH = 9;
    private static final int ROW_CAMERA_INFO = 10;
    private static final int ROW_ZOOM_HEADER = 11;
    private static final int ROW_ZOOM_SLIDER = 12;
    private static final int ROW_LENSES = 13;
    private static final int ROW_ZOOM_INFO = 14;
    private static final int ROW_COMPOSITION_HEADER = 15;
    private static final int ROW_COMPOSITION = 16;
    private static final int ROW_COMPOSITION_INFO = 17;
    private static final int ROW_COUNT = BuildConfig.DEBUG_PRIVATE_VERSION ? 18 : 15;

    private static final int[] BITRATES = {
            750_000,
            1_000_000,
            1_200_000,
            2_000_000
    };

    private RecyclerListView listView;
    private ListAdapter adapter;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        simpleActionBar.setBackButtonImage(R.drawable.ic_ab_back);
        simpleActionBar.setTitle(LocaleController.getString(R.string.RoundVideoSettings));
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frameLayout = new FrameLayout(context);
        fragmentView = frameLayout;

        listView = new RecyclerListView(context);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.setLayoutManager(new LinearLayoutManager(context));
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter = new ListAdapter(context));
        listView.setOnItemClickListener((view, position) -> onRowClicked(position));
        frameLayout.addView(listView, LayoutHelper.createFrame(
                LayoutHelper.MATCH_PARENT,
                LayoutHelper.MATCH_PARENT
        ));
        return fragmentView;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Nullable
    @Override
    protected RecyclerListView getListViewForSimpleGlass() {
        return listView;
    }

    private void onRowClicked(int position) {
        if (position == ROW_OUTPUT_RESOLUTION) {
            showChoice(
                    R.string.RoundVideoOutputResolution,
                    new CharSequence[]{"480p", "360p"},
                    index -> SharedSettings.roundVideoOutputResolution.set(index == 0
                            ? RoundVideoSession.OutputResolution.P480
                            : RoundVideoSession.OutputResolution.P360)
            );
        } else if (position == ROW_CAMERA_RESOLUTION) {
            showChoice(
                    R.string.RoundVideoCameraResolution,
                    new CharSequence[]{
                            LocaleController.getString(R.string.RoundVideoCameraResolutionHigh),
                            LocaleController.getString(R.string.RoundVideoCameraResolutionMedium),
                            LocaleController.getString(R.string.RoundVideoCameraResolutionLow)
                    },
                    index -> SharedSettings.roundVideoCameraResolution.set(
                            RoundVideoSession.CameraResolution.values()[index]
                    )
            );
        } else if (position == ROW_FRAME_RATE) {
            showChoice(
                    R.string.RoundVideoFrameRate,
                    new CharSequence[]{"30 FPS", "60 FPS"},
                    index -> SharedSettings.roundVideoFrameRate.set(index == 0
                            ? RoundVideoSession.FrameRate.FPS_30
                            : RoundVideoSession.FrameRate.FPS_60)
            );
        } else if (position == ROW_BITRATE) {
            CharSequence[] labels = new CharSequence[BITRATES.length];
            for (int i = 0; i < (BITRATES.length - (BuildConfig.DEBUG_PRIVATE_VERSION ? 0 : 1)); i++) {
                labels[i] = formatBitrate(BITRATES[i]);
            }
            showChoice(
                    R.string.RoundVideoBitrate,
                    labels,
                    index -> SharedSettings.roundVideoVideoBitrate.set(BITRATES[index])
            );
        } else if (position == ROW_COMPOSITION) {
            SharedSettings.roundVideoComposition.set(!SharedSettings.roundVideoComposition.get());
            adapter.notifyItemChanged(position);
        } else if (position == ROW_ZOOM_SLIDER) {
            SharedSettings.roundVideoZoomSlider.set(!SharedSettings.roundVideoZoomSlider.get());
            adapter.notifyItemChanged(position);
        } else if (position == ROW_LENSES) {
            SharedSettings.roundVideoLenses.set(!SharedSettings.roundVideoLenses.get());
            adapter.notifyItemChanged(position);
        } else if (position == ROW_DEFAULT_CAMERA) {
            showChoice(
                    R.string.RoundVideoDefaultCamera,
                    new CharSequence[]{
                            LocaleController.getString(R.string.RoundVideoDefaultCameraLast),
                            LocaleController.getString(R.string.RoundVideoFrontCamera),
                            LocaleController.getString(R.string.RoundVideoBackCamera)
                    },
                    index -> SharedSettings.roundVideoDefaultCamera.set(
                            RoundVideoSession.DefaultCamera.values()[index]
                    )
            );
        } else if (position == ROW_FLASH_BRIGHTNESS) {
            showSliderChoice(
                    R.string.RoundVideoFlashBrightness,
                    SharedSettings.roundVideoFlashBrightness.get(), 0, 100,
                    value -> SharedSettings.roundVideoFlashBrightness.set(value)
            );
        } else if (position == ROW_FLASH_WARMTH) {
            showSliderChoice(
                    R.string.RoundVideoFlashWarmth,
                    SharedSettings.roundVideoFlashWarmth.get(), 0, 100,
                    value -> SharedSettings.roundVideoFlashWarmth.set(value)
            );
        }
    }

    private interface IntChoiceHandler {
        void onChoice(int value);
    }

    private void showSliderChoice(int titleResId, int value, int min, int max, IntChoiceHandler handler) {
        final LinearLayout layout = new LinearLayout(getParentActivity());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(AndroidUtilities.dp(20), AndroidUtilities.dp(8), AndroidUtilities.dp(20), AndroidUtilities.dp(4));
        final TextView valueView = new TextView(getParentActivity());
        valueView.setText(String.valueOf(value));
        valueView.setTextSize(18);
        final SeekBar seekBar = new SeekBar(getParentActivity());
        seekBar.setMax(max - min);
        seekBar.setProgress(value - min);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                valueView.setText(String.valueOf(min + progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        layout.addView(valueView);
        layout.addView(seekBar);
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(titleResId));
        builder.setView(layout);
        builder.setPositiveButton(LocaleController.getString(R.string.Done), (dialog, which) -> {
            handler.onChoice(min + seekBar.getProgress());
            adapter.notifyDataSetChanged();
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        showDialog(builder.create());
    }

    private static String defaultCameraLabel(RoundVideoSession.DefaultCamera camera) {
        switch (camera) {
            case FRONT:
                return LocaleController.getString(R.string.RoundVideoFrontCamera);
            case BACK:
                return LocaleController.getString(R.string.RoundVideoBackCamera);
            default:
                return LocaleController.getString(R.string.RoundVideoDefaultCameraLast);
        }
    }

    private void showChoice(int titleResId, CharSequence[] choices, ChoiceHandler handler) {
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(LocaleController.getString(titleResId));
        builder.setItems(choices, (dialog, index) -> {
            handler.onChoice(index);
            adapter.notifyDataSetChanged();
        });
        showDialog(builder.create());
    }

    private static String formatBitrate(int bitrate) {
        if (bitrate % 1_000_000 == 0) {
            return (bitrate / 1_000_000) + " Mbps";
        }
        if (bitrate > 1_000_000) {
            return String.format(Locale.US, "%.1f Mbps", bitrate / 1_000_000f);
        }
        return (bitrate / 1_000) + " kbps";
    }

    private interface ChoiceHandler {
        void onChoice(int index);
    }

    private static String cameraResolutionLabel(RoundVideoSession.CameraResolution resolution) {
        if (resolution == RoundVideoSession.CameraResolution.HIGH) {
            return LocaleController.getString(R.string.RoundVideoCameraResolutionHigh);
        } else if (resolution == RoundVideoSession.CameraResolution.MEDIUM) {
            return LocaleController.getString(R.string.RoundVideoCameraResolutionMedium);
        }
        return LocaleController.getString(R.string.RoundVideoCameraResolutionLow);
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context context;

        private ListAdapter(Context context) {
            this.context = context;
        }

        @Override
        public int getItemCount() {
            return ROW_COUNT;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int position = holder.getAdapterPosition();
            return position == ROW_OUTPUT_RESOLUTION
                    || position == ROW_CAMERA_RESOLUTION
                    || position == ROW_FRAME_RATE
                    || position == ROW_BITRATE
                    || position == ROW_COMPOSITION
                    || position == ROW_DEFAULT_CAMERA
                    || position == ROW_FLASH_BRIGHTNESS
                    || position == ROW_FLASH_WARMTH
                    || position == ROW_ZOOM_SLIDER
                    || position == ROW_LENSES;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            if (viewType == TYPE_HEADER) {
                view = new HeaderCell(context);
            } else if (viewType == TYPE_CHECK) {
                view = new TextCheckCell(context);
            } else if (viewType == TYPE_VALUE) {
                TextSettingsCell cell = new TextSettingsCell(context);
                cell.setCanDisable(true);
                view = cell;
            } else {
                view = new TextInfoPrivacyCell(context);
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(
                    RecyclerView.LayoutParams.MATCH_PARENT,
                    RecyclerView.LayoutParams.WRAP_CONTENT
            ));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (holder.getItemViewType() == TYPE_HEADER) {
                HeaderCell cell = (HeaderCell) holder.itemView;
                cell.setText(position == ROW_GENERAL_HEADER
                        ? LocaleController.getString(R.string.RoundVideoGeneral)
                        : position == ROW_CAMERA_HEADER
                        ? LocaleController.getString(R.string.RoundVideoCameraHeader)
                        : position == ROW_ZOOM_HEADER
                        ? LocaleController.getString(R.string.RoundVideoZoomHeader)
                        : LocaleController.getString(R.string.RoundVideoComposition));
            } else if (holder.getItemViewType() == TYPE_CHECK) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                if (position == ROW_ZOOM_SLIDER) {
                    cell.setTextAndCheck(
                            LocaleController.getString(R.string.RoundVideoZoomSlider),
                            SharedSettings.roundVideoZoomSlider.get(),
                            false
                    );
                } else if (position == ROW_LENSES) {
                    cell.setTextAndCheck(
                            LocaleController.getString(R.string.RoundVideoLenses),
                            SharedSettings.roundVideoLenses.get(),
                            false
                    );
                } else {
                    cell.setTextAndCheck(
                            LocaleController.getString(R.string.RoundVideoCompositionEnabled),
                            SharedSettings.roundVideoComposition.get(),
                            false
                    );
                }
            } else if (holder.getItemViewType() == TYPE_VALUE) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (position == ROW_OUTPUT_RESOLUTION) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoOutputResolution),
                            SharedSettings.roundVideoOutputResolution.get().getSize() + "p",
                            true
                    );
                } else if (position == ROW_CAMERA_RESOLUTION) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoCameraResolution),
                            cameraResolutionLabel(SharedSettings.roundVideoCameraResolution.get()),
                            true
                    );
                } else if (position == ROW_FRAME_RATE) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoFrameRate),
                            SharedSettings.roundVideoFrameRate.get().getValue() + " FPS",
                            true
                    );
                } else if (position == ROW_DEFAULT_CAMERA) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoDefaultCamera),
                            defaultCameraLabel(SharedSettings.roundVideoDefaultCamera.get()),
                            true
                    );
                } else if (position == ROW_FLASH_BRIGHTNESS) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoFlashBrightness),
                            SharedSettings.roundVideoFlashBrightness.get() + "%",
                            true
                    );
                } else if (position == ROW_FLASH_WARMTH) {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoFlashWarmth),
                            SharedSettings.roundVideoFlashWarmth.get() + "%",
                            true
                    );
                } else {
                    cell.setTextAndValue(
                            LocaleController.getString(R.string.RoundVideoBitrate),
                            formatBitrate(SharedSettings.roundVideoVideoBitrate.get()),
                            false
                    );
                }
            } else {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(position == ROW_GENERAL_INFO
                        ? LocaleController.getString(R.string.RoundVideoGeneralInfo)
                        : position == ROW_CAMERA_INFO
                        ? LocaleController.getString(R.string.RoundVideoCameraInfo)
                        : position == ROW_ZOOM_INFO
                        ? LocaleController.getString(R.string.RoundVideoZoomInfo)
                        : LocaleController.getString(R.string.RoundVideoCompositionInfo));
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == ROW_GENERAL_HEADER || position == ROW_CAMERA_HEADER || position == ROW_ZOOM_HEADER || position == ROW_COMPOSITION_HEADER) {
                return TYPE_HEADER;
            }
            if (position == ROW_COMPOSITION || position == ROW_ZOOM_SLIDER || position == ROW_LENSES) {
                return TYPE_CHECK;
            }
            if (position == ROW_GENERAL_INFO || position == ROW_CAMERA_INFO || position == ROW_ZOOM_INFO || position == ROW_COMPOSITION_INFO) {
                return TYPE_INFO;
            }
            return TYPE_VALUE;
        }
    }
}
