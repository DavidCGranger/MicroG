/*
 * Copyright (C) 2013-2017 microG Project Team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.microg.gms.auth.login;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import android.support.annotation.StringRes;

import com.mgoogle.android.gms.R;

public abstract class AssistantActivity extends Activity {
    private static final int TITLE_MIN_HEIGHT = 64;
    private static final double TITLE_WIDTH_FACTOR = (8.0 / 18.0);

    private boolean lowTitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.login_assistant);
        formatTitle();
        findViewById(R.id.middle_button).setOnClickListener(v -> onMiddleButtonClicked());
        findViewById(R.id.next_button).setOnClickListener(v -> onNextButtonClicked());
        findViewById(R.id.back_button).setOnClickListener(v -> onBackButtonClicked());
    }

    /** A low title on any screen, for a page that needs the room. */
    protected void setLowTitle() {
        lowTitle = true;
        formatTitle();
    }

    @SuppressLint("WrongViewCast")
    private void formatTitle() {
        if (!lowTitle && getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT) {
            double widthPixels = (double) (getResources().getDisplayMetrics().widthPixels);
            findViewById(R.id.title_container).getLayoutParams().height =
                    // (On a low screen the page needs the room more.)
                    Math.max(dpToPx(TITLE_MIN_HEIGHT), Math.min((int) (dpToPx(TITLE_MIN_HEIGHT) + (TITLE_WIDTH_FACTOR * widthPixels)),
                            getResources().getDisplayMetrics().heightPixels / 4));
        } else {
            findViewById(R.id.title_container).getLayoutParams().height = dpToPx(TITLE_MIN_HEIGHT);
        }
    }

    /** Narrow screens (320dp and less) and long words: the bar's buttons get less room around their text, then smaller text. */
    private void fitButtons() {
        int[] ids = {R.id.back_button, R.id.middle_button, R.id.next_button};
        float density = getResources().getDisplayMetrics().density;
        for (float size = 16, padding = 24; size >= 10; ) {
            float width = 0;
            for (int id : ids) {
                Button button = (Button) findViewById(id);
                if (button.getVisibility() != View.VISIBLE) continue;
                button.setTextSize(size);
                button.setMinimumWidth(0);
                button.setMinWidth(0);
                button.setPadding((int) (padding * density), 0, (int) (padding * density), 0);
                width += button.getPaint().measureText(button.getText().toString().toUpperCase()) + 2 * (int) (padding * density) + 1;
            }
            if (width <= getResources().getDisplayMetrics().widthPixels) return;
            if (padding > 8) padding -= 4; else size--;
        }
    }

    public void setMiddleButtonText(CharSequence text) {
        Button button = (Button) findViewById(R.id.middle_button);
        button.setVisibility(text == null ? View.GONE : View.VISIBLE);
        if (text != null) button.setText(text);
        fitButtons();
    }

    public void setNextButtonText(@StringRes int res) {
        setNextButtonText(getText(res));
    }

    public void setNextButtonText(CharSequence text) {
        if (text == null) {
            findViewById(R.id.next_button).setVisibility(View.GONE);
        } else {
            findViewById(R.id.next_button).setVisibility(View.VISIBLE);
            ((Button) findViewById(R.id.next_button)).setText(text);
        }
        fitButtons();
    }

    public void setBackButtonText(@StringRes int res) {
        setBackButtonText(getText(res));
    }

    public void setBackButtonText(CharSequence text) {
        if (text == null) {
            findViewById(R.id.back_button).setVisibility(View.GONE);
        } else {
            findViewById(R.id.back_button).setVisibility(View.VISIBLE);
            ((Button) findViewById(R.id.back_button)).setText(text);
        }
        fitButtons();
    }

    protected void onMiddleButtonClicked() {

    }

    protected void onNextButtonClicked() {

    }

    protected void onBackButtonClicked() {

    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        formatTitle();
        fitButtons();
    }

    @Override
    protected void onTitleChanged(CharSequence title, int color) {
        super.onTitleChanged(title, color);
        ((TextView) findViewById(R.id.title)).setText(title);
    }

    public int dpToPx(int dp) {
        DisplayMetrics displayMetrics = getResources().getDisplayMetrics();
        return Math.round(dp * (displayMetrics.xdpi / DisplayMetrics.DENSITY_DEFAULT));
    }
}
