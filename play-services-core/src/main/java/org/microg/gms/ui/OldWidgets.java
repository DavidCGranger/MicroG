/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.TextView;

/** What SettingsActivity's rows have of the support libraries, for Android 1.5 on. */
final class OldWidgets {
    private OldWidgets() {
    }

    /** A row made of old_settings_row: all of its text, and its icon (in the accent color, unless it is an app's). */
    static void bind(View row, Drawable icon, boolean colored) {
        TextView title = (TextView) row.findViewById(android.R.id.title);
        title.setVisibility(title.getText().length() == 0 ? View.GONE : View.VISIBLE);
        ImageView image = (ImageView) row.findViewById(android.R.id.icon);
        image.setImageDrawable(icon);
        View frame = row.findViewById(com.mgoogle.android.gms.R.id.icon_frame);
        if (frame != null) frame.setVisibility(icon == null ? View.GONE : View.VISIBLE);
        if (icon != null && !colored) image.setColorFilter(accent(row), PorterDuff.Mode.SRC_ATOP);
        else image.setColorFilter(null);
    }

    /** Makes a check box look like today's switch. */
    static void makeSwitch(CompoundButton box, boolean onBar) {
        box.setButtonDrawable(new Switch(box.getResources().getDisplayMetrics().density, onBar ? 0xffffffff : accent(box), onBar));
    }

    private static int accent(View view) {
        return view.getResources().getColor(com.mgoogle.android.gms.R.color.old_settings_accent);
    }

    private static final class Switch extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF track = new RectF();
        private final float unit;
        private final int color;
        private final boolean onBar;

        Switch(float unit, int color, boolean onBar) {
            this.unit = unit;
            this.color = color;
            this.onBar = onBar;
        }

        @Override
        public void draw(Canvas canvas) {
            boolean on = false, enabled = false;
            for (int state : getState()) {
                if (state == android.R.attr.state_checked) on = true;
                if (state == android.R.attr.state_enabled) enabled = true;
            }
            float left = getBounds().left, middle = getBounds().exactCenterY();
            track.set(left + 3 * unit, middle - 7 * unit, left + 37 * unit, middle + 7 * unit);
            paint.setColor(on ? color : onBar ? 0xffffffff : 0xff000000);
            paint.setAlpha(on && enabled ? 0x80 : 0x40);
            canvas.drawRoundRect(track, 7 * unit, 7 * unit, paint);
            float x = left + (on ? 29 : 11) * unit;
            paint.setColor(0x30000000);
            canvas.drawCircle(x, middle + unit, 10.5f * unit, paint);
            paint.setColor(!enabled ? 0xffbdbdbd : on ? color : 0xfffafafa);
            canvas.drawCircle(x, middle, 10 * unit, paint);
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] state) {
            invalidateSelf();
            return true;
        }

        @Override
        public int getIntrinsicWidth() {
            return (int) (40 * unit);
        }

        @Override
        public int getIntrinsicHeight() {
            return (int) (24 * unit);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
