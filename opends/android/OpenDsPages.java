// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Arrays;
import java.util.function.IntConsumer;

/** UI-thread owner of the lower panel. Unity sends immutable snapshots, never view objects. */
final class OpenDsPages extends LinearLayout {
    private static final int GOLD = 0xffffce58, TEXT = 0xfff4f8f2, BACK = 0xff111d1e;
    private final LinearLayout tabs, rows;
    private final ScrollView scroller;
    private final SurfaceView surface;
    private final IntConsumer send;
    private final String[] pages = {"Map", "Nearby", "Run", "Gear"};
    private final String[] content = {"", "", "", ""};
    private boolean menu;
    private int selected;
    private int[] commands = {};
    private String[] names = {};

    OpenDsPages(Context context, SurfaceView surface, IntConsumer send) {
        super(context);
        this.surface = surface;
        this.send = send;
        setOrientation(VERTICAL);
        setBackgroundColor(BACK);
        tabs = new LinearLayout(context);
        for (int i = 0; i < pages.length; i++) {
            final int index = i;
            Button button = button(pages[i]);
            button.setOnClickListener(v -> select(index));
            tabs.addView(button, new LayoutParams(0, dp(48), 1));
        }
        addView(tabs, new LayoutParams(-1, -2));
        FrameLayout body = new FrameLayout(context);
        body.addView(surface);
        rows = new LinearLayout(context);
        rows.setOrientation(VERTICAL);
        rows.setPadding(dp(16), dp(12), dp(16), dp(16));
        scroller = new ScrollView(context);
        scroller.addView(rows);
        body.addView(scroller);
        addView(body, new LayoutParams(-1, 0, 1));
        select(0);
    }

    private int dp(int size) { return Math.round(size * getResources().getDisplayMetrics().density); }

    private Button button(String label) {
        Button b = new Button(getContext());
        b.setAllCaps(false);
        b.setText(label);
        b.setTextColor(TEXT);
        b.setTextSize(16);
        b.setMinHeight(dp(48));
        b.setBackgroundColor(0xff223638);
        return b;
    }

    private void select(int page) {
        selected = page;
        tabs.setVisibility(menu ? GONE : VISIBLE);
        for (int i = 0; i < tabs.getChildCount(); i++) {
            Button b = (Button)tabs.getChildAt(i);
            b.setTextColor(i == page ? BACK : TEXT);
            b.setBackgroundColor(i == page ? GOLD : 0xff223638);
        }
        boolean map = !menu && page == 0;
        surface.setVisibility(map ? VISIBLE : GONE);
        scroller.setVisibility(map ? GONE : VISIBLE);
        scroller.scrollTo(0, 0);
        if (!map) render();
    }

    private void render() {
        rows.removeAllViews();
        TextView title = new TextView(getContext());
        title.setText(menu ? content[0] : pages[selected]);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(GOLD);
        rows.addView(title);
        if (!menu) {
            TextView value = new TextView(getContext());
            value.setText(content[selected]);
            value.setTextSize(18);
            value.setTextColor(TEXT);
            value.setLineSpacing(dp(8), 1);
            value.setPadding(0, dp(12), 0, 0);
            rows.addView(value);
            return;
        }
        for (int i = 0; i < commands.length; i++) {
            final int token = commands[i];
            Button b = button(names[i]);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setPadding(dp(16), dp(8), dp(16), dp(8));
            b.setOnClickListener(v -> send.accept(token));
            LayoutParams params = new LayoutParams(-1, -2);
            params.topMargin = dp(6);
            rows.addView(b, params);
        }
    }

    void update(String scene, String nearby, String run, String gear, String[] labels, int[] actions) {
        if (labels.length != actions.length) return;
        boolean nextMenu = !scene.isEmpty();
        boolean changed = menu != nextMenu || !content[0].equals(scene);
        boolean refresh = menu ? !Arrays.equals(names, labels) || !Arrays.equals(commands, actions)
            : selected != 0 && !content[selected].equals(selected == 1 ? nearby : selected == 2 ? run : gear);
        menu = nextMenu;
        content[0] = scene;
        content[1] = nearby;
        content[2] = run;
        content[3] = gear;
        commands = actions;
        names = labels;
        if (changed) select(0);
        else if (refresh) render();
    }
}
