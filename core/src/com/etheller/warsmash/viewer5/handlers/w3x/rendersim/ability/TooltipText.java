package com.etheller.warsmash.viewer5.handlers.w3x.rendersim.ability;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

import com.etheller.warsmash.units.GameObject;

/**
 * Fills the object data's values into the texts of tooltips: a reference is written &lt;id,field&gt;, or
 * &lt;id,field,%&gt; for a share shown as a percentage. The game and the launcher's hotkey page both read their texts
 * here, so that they show the same numbers.
 */
public final class TooltipText {
	private TooltipText() {
	}

	/**
	 * @param objects     the object of a rawcode, or null when there is none
	 * @param nameMissing whether a reference to an object that is not there is shown, or left out
	 */
	public static String resolve(final String text, final Function<String, GameObject> objects,
			final boolean nameMissing) {
		return resolve(text, objects, nameMissing, null);
	}

	/** @param reading the references whose values are being read, which cannot be part of their own value; or null */
	private static String resolve(final String text, final Function<String, GameObject> objects,
			final boolean nameMissing, final Set<String> reading) {
		if (text.indexOf('<') == -1) {
			return text;
		}
		final StringBuilder out = new StringBuilder(text.length());
		int at = 0;
		while (true) {
			// A comparison sign in the text, before a reference or after it, belongs to no reference.
			final int firstOpen = text.indexOf('<', at);
			final int close = firstOpen == -1 ? -1 : text.indexOf('>', firstOpen);
			if (close == -1) {
				return out.append(text, at, text.length()).toString();
			}
			final int open = text.lastIndexOf('<', close);
			out.append(text, at, open);
			final String reference = text.substring(open + 1, close);
			String value = value(reference, objects, nameMissing);
			if (value.indexOf('<') != -1) {
				final Set<String> nested = reading == null ? new HashSet<>() : reading;
				if (nested.add(reference)) {
					value = resolve(value, objects, nameMissing, nested);
					nested.remove(reference);
				}
				else {
					value = "";
				}
			}
			out.append(value);
			at = close + 1;
		}
	}

	private static String value(final String reference, final Function<String, GameObject> objects,
			final boolean nameMissing) {
		final String[] parts = reference.split(",");
		for (int i = 0; i < parts.length; i++) {
			parts[i] = parts[i].trim();
		}
		final boolean percent = (parts.length == 3) && "%".equals(parts[2]);
		if ((parts.length != 2) && !percent) {
			return "";
		}
		final GameObject object = find(parts[0], objects);
		if (object == null) {
			return nameMissing ? reference + "{missing}" : "";
		}
		final String field = heldField(object, parts[1]);
		return percent ? percent(object.readSLKTagFloat(field)) : number(object.readSLKTag(field));
	}

	/** A field of a level above the ability's last is that of the last one (DataA5 of three levels is DataA3). */
	private static String heldField(final GameObject object, final String field) {
		int digits = field.length();
		while ((digits > 0) && (field.charAt(digits - 1) >= '0') && (field.charAt(digits - 1) <= '9')) {
			digits--;
		}
		// nothing has a level of more digits; a longer number is no level
		if ((digits == field.length()) || ((field.length() - digits) > 8)) {
			return field;
		}
		final int levels = object.readSLKTagInt("levels");
		return (levels > 0) && (Integer.parseInt(field.substring(digits)) > levels)
				? field.substring(0, digits) + levels : field;
	}

	/**
	 * The object a reference names. The editor writes a custom object as "custom:base" (&lt;A03X:ACnr,DataA1&gt;), so the
	 * part before the colon is looked up first, then the one after it.
	 */
	static GameObject find(final String reference, final Function<String, GameObject> objects) {
		for (final String rawcode : reference.split(":")) {
			final GameObject object = objects.apply(rawcode);
			if (object != null) {
				return object;
			}
		}
		return null;
	}

	/** The small addition keeps 0.29 * 100 (28.999998 in float) from showing as 28, and -0.29 from showing as -28. */
	private static String percent(final float share) {
		return Integer.toString((int) ((share * 100f) + (share < 0 ? -0.001f : 0.001f)));
	}

	/** A map's real value is kept as 400.0, or 1.0E7 from ten million on, which a tooltip shows as 400 and 10000000. */
	private static String number(final String value) {
		if (value.matches("-?\\d+\\.\\d+E-?\\d+")) {
			return new BigDecimal(value).stripTrailingZeros().toPlainString();
		}
		return value.matches("-?\\d+\\.0") ? value.substring(0, value.length() - 2) : value;
	}

	/**
	 * The title of a skill to learn, whose %d is the level it would get. Any other per cent sign is the map's own text
	 * ("+10% damage").
	 */
	public static String learnTip(final String tip, final int level) {
		return tip.replace("%d", Integer.toString(level)).replace("%%", "%");
	}

	/**
	 * The learn title standing in for a skill that has no text of its own: it names the level the hero has, not the one
	 * learning would give, which a skill at its last level does not have.
	 */
	public static String learnedTip(final String tip, final int level) {
		return learnTip(tip, Math.max(level, 1));
	}
}
