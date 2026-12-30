package app.ra1nify.f4t.extension.twitter;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

import app.ra1nify.f4t.extension.twitter.backend.BackendTypes;
import app.ra1nify.f4t.extension.twitter.backend.ExploreTypes;
import app.ra1nify.f4t.extension.twitter.backend.HarpyBackend;

/**
 * Notification detail timeline (NotificationDetailTimelineQuery): the tweets
 * behind one aggregate notification, opened from the notifications tab when
 * the notification has no single target tweet.
 */
final class NotificationDetailPage implements HarpyPage, TweetCardView.Listener {

    private final Activity activity;
    private final TimelinePage.Host host;
    private final NotificationModel notification;
    private HarpyTheme theme;
    private final int topInsetPx;

    private LinearLayout rootView;
    private LinearLayout contentBox;
    private boolean destroyed;
    private boolean loading = true;
    private boolean loadFailed;
    private final List<TweetModel> tweets = new ArrayList<>();
    private String bottomCursor = "";
    private boolean loadingMore;
    private int generation;

    NotificationDetailPage(Activity activity, TimelinePage.Host host, HarpyTheme theme,
                           int topInsetPx, NotificationModel notification) {
        this.activity = activity;
        this.host = host;
        this.theme = theme != null ? theme : HarpyTheme.predefined(0);
        this.topInsetPx = Math.max(0, topInsetPx);
        this.notification = notification;
    }

    @Override
    public View onCreateView() {
        if (rootView != null) return rootView;
        rootView = new LinearLayout(activity);
        rootView.setOrientation(LinearLayout.VERTICAL);
        paintRootBackground();

        View spacer = new View(activity);
        rootView.addView(spacer, new LinearLayout.LayoutParams(-1, topInsetPx));
        rootView.addView(buildHeader(), new LinearLayout.LayoutParams(-1, dp(56)));

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        contentBox = new LinearLayout(activity);
        contentBox.setOrientation(LinearLayout.VERTICAL);
        contentBox.setPadding(dp(16), dp(12), dp(16), dp(32));
        scroll.addView(contentBox, new ScrollView.LayoutParams(-1, -2));
        rootView.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        scroll.setOnScrollChangeListener(new View.OnScrollChangeListener() {
            @Override
            public void onScrollChange(View v, int scrollX, int scrollY,
                                       int oldScrollX, int oldScrollY) {
                if (scrollY + v.getHeight() >= v.getMeasuredHeight() - dp(200)) {
                    loadMore();
                }
            }
        });

        render();
        load(false);
        return rootView;
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(6), dp(12), dp(6));

        ImageView back = HarpyIcons.create(activity, HarpyIcons.Icon.BACK_CHEVRON,
                dp(20), theme.accent);
        back.setPadding(dp(10), dp(10), dp(10), dp(10));
        back.setBackground(HarpyButtons.transparentRipple(activity, theme, 20));
        HarpyA11y.button(back, HarpyI18n.t("common.back", "back"));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                activity.onBackPressed();
            }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(40), dp(40)));

        TextView title = new TextView(activity);
        String text = notification != null && notification.message != null
                ? notification.message.trim() : "";
        int nl = text.indexOf('\n');
        if (nl >= 0) text = text.substring(0, nl).trim();
        title.setText(!text.isEmpty()
                ? text : HarpyI18n.t("notifications.detail_title", "notification"));
        title.setTextSize(16 + theme.fontDelta);
        title.setTypeface(Fonts.comfortaa(activity, true));
        title.setTextColor(theme.text);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.leftMargin = dp(8);
        header.addView(title, tlp);
        return header;
    }

    private void load(final boolean more) {
        if (destroyed || notification == null
                || notification.notificationId == null
                || notification.notificationId.trim().isEmpty()
                || !HarpyBackend.isInstalled()) {
            loading = false;
            loadFailed = true;
            if (!destroyed) render();
            return;
        }
        if (more) {
            if (loadingMore || bottomCursor == null || bottomCursor.isEmpty()) return;
            loadingMore = true;
        } else {
            loading = true;
            loadFailed = false;
        }
        final int gen = ++generation;
        HarpyBackend.get().search().fetchNotificationDetailTimeline(
                notification.notificationId.trim(), more ? bottomCursor : null,
                new BackendTypes.Callback<ExploreTypes.ExploreFeed>() {
                    @Override
                    public void onSuccess(final ExploreTypes.ExploreFeed feed) {
                        if (destroyed) return;
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (destroyed || gen != generation) return;
                                loading = false;
                                loadingMore = false;
                                loadFailed = false;
                                if (feed != null) {
                                    if (!more) tweets.clear();
                                    if (feed.tweets != null) tweets.addAll(feed.tweets);
                                    bottomCursor = feed.bottomCursor != null
                                            ? feed.bottomCursor : "";
                                }
                                render();
                            }
                        });
                    }

                    @Override
                    public void onError(BackendTypes.Error err) {
                        if (destroyed) return;
                        activity.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (destroyed || gen != generation) return;
                                loading = false;
                                loadingMore = false;
                                if (!more) loadFailed = true;
                                render();
                            }
                        });
                    }
                });
    }

    private void loadMore() {
        load(true);
    }

    private void render() {
        if (contentBox == null) return;
        contentBox.removeAllViews();
        if (loading && tweets.isEmpty()) {
            FrameLayout spinWrap = new FrameLayout(activity);
            spinWrap.setPadding(0, dp(36), 0, dp(36));
            spinWrap.addView(new HarpySpinner(activity, theme),
                    new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
            contentBox.addView(spinWrap, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (loadFailed && tweets.isEmpty()) {
            contentBox.addView(new ErrorRetryView(activity, theme,
                    HarpyI18n.t("common.load_failed", "something went wrong"),
                    new Runnable() {
                        @Override
                        public void run() {
                            load(false);
                        }
                    }), new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (tweets.isEmpty()) {
            TextView empty = new TextView(activity);
            empty.setText(HarpyI18n.t("explore.empty", "nothing here yet"));
            empty.setTextSize(14 + theme.fontDelta);
            empty.setTypeface(Fonts.openSans(activity, false));
            empty.setTextColor(theme.subtext);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(24), 0, dp(8));
            contentBox.addView(empty, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        for (int i = 0; i < tweets.size(); i++) {
            TweetModel tweet = tweets.get(i);
            if (tweet == null) continue;
            TweetCardView card = new TweetCardView(activity, theme, this);
            card.bind(tweet);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (i > 0) lp.topMargin = dp(12);
            contentBox.addView(card, lp);
        }
        if (loadingMore) {
            TextView loadingText = new TextView(activity);
            loadingText.setText(HarpyI18n.t("common.loading", "loading..."));
            loadingText.setTextSize(13 + theme.fontDelta);
            loadingText.setTypeface(Fonts.openSans(activity, false));
            loadingText.setTextColor(theme.subtext);
            loadingText.setGravity(Gravity.CENTER);
            loadingText.setPadding(0, dp(16), 0, dp(8));
            contentBox.addView(loadingText, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private void paintRootBackground() {
        if (rootView == null) return;
        if (theme.backgroundColors != null && theme.backgroundColors.length >= 2) {
            rootView.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, theme.backgroundColors));
        } else {
            rootView.setBackgroundColor(theme.background);
        }
    }

    @Override
    public void onThemeChanged(HarpyTheme newTheme) {
        if (newTheme == null || destroyed) return;
        theme = newTheme;
        if (rootView == null) return;
        paintRootBackground();
        render();
    }

    @Override
    public void onDestroy() {
        destroyed = true;
        generation++;
    }

    // ---- TweetCardView.Listener ----

    @Override
    public void onOpenTweet(TweetModel model) {
        if (host != null) host.openTweetDetail(model);
    }

    @Override
    public void onOpenAuthor(TweetModel model) {
        if (model != null && model.authorHandle != null && !model.authorHandle.isEmpty()
                && activity instanceof HarpyActivity) {
            ((HarpyActivity) activity).openMiniProfile(
                    model.authorHandle, model.authorName, model.avatarUrl, model.authorId);
            return;
        }
        if (host != null) host.openAuthor(model);
    }

    @Override
    public void onMediaClick(TweetModel model, int index) {
        NavIntents.openMedia(activity, model, index);
    }

    @Override
    public void onMediaLongClick(TweetModel model, int index) {
        if (model != null && index >= 0 && index < model.mediaUrls.size()) {
            MediaActionsSheet.show(activity, theme, model.mediaUrls.get(index));
        }
    }

    @Override
    public void onLike(final TweetModel model) {
        if (model == null) return;
        model.liked = !model.liked;
        if (model.likeCount >= 0) {
            model.likeCount += model.liked ? 1 : -1;
            if (model.likeCount < 0) model.likeCount = 0;
        }
        PostActions.setLiked(model, model.liked, new Runnable() {
            @Override
            public void run() {
                if (!destroyed) render();
            }
        });
        render();
    }

    @Override
    public void onReply(TweetModel model) {
        if (host != null) host.openReply(model);
    }

    @Override
    public void onMore(final TweetModel model) {
        TweetActionsSheet.show(activity, theme, model, new TweetActionsSheet.Listener() {
            @Override
            public void onReply(TweetModel clicked) {
                if (host != null) host.openReply(clicked);
            }

            @Override
            public void onQuote(TweetModel clicked) {
                if (host != null) host.openQuote(clicked);
            }

            @Override
            public void onDeleted(TweetModel clicked) {
                if (clicked == null) return;
                for (int i = tweets.size() - 1; i >= 0; i--) {
                    if (tweets.get(i) != null && tweets.get(i).tweetId == clicked.tweetId) {
                        tweets.remove(i);
                    }
                }
                if (!destroyed) render();
            }
        });
    }

    @Override
    public void onRetweetMenu(TweetModel model, View anchor) {
        RetweetPopup.show(anchor, theme, model, new RetweetPopup.Listener() {
            @Override
            public void onRetweetToggled(TweetModel target) {
                if (!destroyed) render();
            }

            @Override
            public void onQuote(TweetModel target) {
                if (host != null) host.openQuote(target);
            }

            @Override
            public void onViewRetweeters(TweetModel target) {
                if (host != null) host.openRetweeters(target);
            }
        });
    }

    private int dp(float value) {
        return HarpySpacing.dp(activity, value);
    }
}
