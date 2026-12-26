package com.pocketbros.input;

/**
 * Serializable definition of one on-screen control button or action toggle.
 */
public class ControlElement {
    public String id;
    public String label;
    /** "KEY", "MOUSE_RIGHT", "SCROLL_UP", "SCROLL_DOWN", "TOGGLE_CONTROLS", "TOGGLE_HOVER", "KEYBOARD" */
    public String type;
    /** XKeycode name when type=="KEY", e.g. "KEY_SPACE", "KEY_ENTER", "KEY_ESC". */
    public String binding;
    /** "CIRCLE" or "ROUND_RECT". */
    public String shape = "ROUND_RECT";
    public float x; // 0..1 relative center X
    public float y; // 0..1 relative center Y
    public float scale = 1.0f;
    public float alpha = 0.65f;
    public boolean isToggle = false;
    public transient boolean active = false;
    public transient boolean toggleOn = false;
    public transient int pointerId = -1;

    public ControlElement() {}

    public ControlElement(String id, String label, String type, String binding,
                          String shape, float x, float y, float scale, float alpha, boolean isToggle) {
        this.id = id;
        this.label = label;
        this.type = type;
        this.binding = binding;
        this.shape = shape;
        this.x = x;
        this.y = y;
        this.scale = scale;
        this.alpha = alpha;
        this.isToggle = isToggle;
    }
}
