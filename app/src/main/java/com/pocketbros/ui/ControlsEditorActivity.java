package com.pocketbros.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.pocketbros.input.ControlElement;
import com.pocketbros.input.InputControlsView;

/**
 * Drag-and-snap editor for Battle Brothers on-screen controls.
 */
public class ControlsEditorActivity extends AppCompatActivity {

    private InputControlsView editorView;
    private ControlElement selected;
    private SeekBar sbScale, sbAlpha;
    private TextView tvSelected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF120F0C);

        editorView = new InputControlsView(this);
        editorView.setEditMode(true);
        editorView.setSnapToGrid(true);
        editorView.setActionCallback(new InputControlsView.ActionCallback() {
            @Override public void onToggleHoverMode(boolean enabled) {}
            @Override public void onShowKeyboard() {}
            @Override
            public void onElementSelected(ControlElement el) {
                selected = el;
                if (el == null) {
                    tvSelected.setText("Tap a button to edit • Drag to move");
                    sbScale.setEnabled(false);
                    sbAlpha.setEnabled(false);
                } else {
                    tvSelected.setText("Selected: " + el.label);
                    sbScale.setEnabled(true);
                    sbAlpha.setEnabled(true);
                    sbScale.setProgress((int) ((el.scale - 0.5f) * 100));
                    sbAlpha.setProgress((int) (el.alpha * 100));
                }
            }
        });
        root.addView(editorView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xDD1E1914);
        bar.setPadding(24, 14, 24, 14);

        tvSelected = new TextView(this);
        tvSelected.setText("Tap a button to edit • Drag to move");
        tvSelected.setTextColor(0xFFF3E6C8);
        tvSelected.setTextSize(12);
        bar.addView(tvSelected, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        sbScale = new SeekBar(this);
        sbScale.setMax(100);
        sbScale.setEnabled(false);
        sbScale.setOnSeekBarChangeListener(simpleSeek(p -> {
            if (selected != null) { selected.scale = 0.5f + (p / 100f); editorView.invalidate(); }
        }));
        bar.addView(newLabel("Size"));
        bar.addView(sbScale, new LinearLayout.LayoutParams(180, LinearLayout.LayoutParams.WRAP_CONTENT));

        sbAlpha = new SeekBar(this);
        sbAlpha.setMax(100);
        sbAlpha.setEnabled(false);
        sbAlpha.setOnSeekBarChangeListener(simpleSeek(p -> {
            if (selected != null) { selected.alpha = Math.max(0.2f, p / 100f); editorView.invalidate(); }
        }));
        bar.addView(newLabel("Alpha"));
        bar.addView(sbAlpha, new LinearLayout.LayoutParams(180, LinearLayout.LayoutParams.WRAP_CONTENT));

        Button btnReset = new Button(this);
        btnReset.setText("Reset");
        btnReset.setOnClickListener(v -> {
            editorView.resetLayout(this);
            Toast.makeText(this, "Layout reset", Toast.LENGTH_SHORT).show();
        });
        bar.addView(btnReset);

        Button btnSave = new Button(this);
        btnSave.setText("Save");
        btnSave.setOnClickListener(v -> {
            editorView.saveLayout(this);
            Toast.makeText(this, "Controls saved", Toast.LENGTH_SHORT).show();
            finish();
        });
        bar.addView(btnSave);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        barLp.gravity = Gravity.BOTTOM;
        root.addView(bar, barLp);

        setContentView(root);
    }

    private TextView newLabel(String txt) {
        TextView tv = new TextView(this);
        tv.setText(txt);
        tv.setTextColor(0xFFB7A88E);
        tv.setPadding(16, 0, 4, 0);
        return tv;
    }

    private interface IntConsumer { void accept(int v); }

    private SeekBar.OnSeekBarChangeListener simpleSeek(IntConsumer c) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { if (u) c.accept(p); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };
    }
}
