package pl.vsake.gadacz.gui;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** Prosty suwak: wartość od min do max, z etykietą liczoną z wartości. */
public final class Slider extends AbstractSliderButton {
	private final double min;
	private final double max;
	private final DoubleFunction<String> label;
	private final DoubleConsumer onChange;

	public Slider(int x, int y, int w, double min, double max, double value, DoubleFunction<String> label, DoubleConsumer onChange) {
		super(x, y, w, 20, Component.empty(), (clamp(value, min, max) - min) / (max - min));
		this.min = min;
		this.max = max;
		this.label = label;
		this.onChange = onChange;
		updateMessage();
	}

	private static double clamp(double v, double lo, double hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	public double realValue() {
		return min + value * (max - min);
	}

	@Override
	protected void updateMessage() {
		setMessage(Component.literal(label.apply(realValue())));
	}

	@Override
	protected void applyValue() {
		onChange.accept(realValue());
	}

	public static String percent(String name, double v) {
		return name + ": " + Math.round(v * 100) + "%";
	}
}
