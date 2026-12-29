package com.etheller.warsmash.viewer5.handlers.w3x.simulation.orders;

import java.util.Locale;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.etheller.warsmash.util.Log;

public class OrderIdUtils {
	private static final Map<Integer, String> orderIdToString = new HashMap<>();
	private static final Map<String, Integer> stringToOrderId = new HashMap<>();
	// Measured on 1.29: OrderId2String gives null for these, OrderId("stunned") is 0.
	private static final Set<Integer> NO_STRING = new HashSet<>(
			Arrays.asList(OrderIds.stunned, OrderIds.skillmenu, OrderIds.smartvariant));

	static {
		for (final Field field : OrderIds.class.getDeclaredFields()) {
			final String name = field.getName();
			try {
				final Object value = field.get(null);
				if ((value instanceof Integer) && !NO_STRING.contains(value)) {
					final Integer orderId = (Integer) value;
					orderIdToString.put(orderId, name);
					stringToOrderId.put(name, orderId);
				}
			}
			catch (final IllegalArgumentException e) {
				Log.error(e);
			}
			catch (final IllegalAccessException e) {
				Log.error(e);
			}
		}
	}

	// Measured on 1.29: scripts know an order name (OrderId, the order natives) only for ids outside these ranges;
	// item, upgrade and several unit orders have an id but no name.
	private static final int[] SCRIPT_UNNAMED_IDS = {
		851974, 851979, 851982, 851982, 851987, 851987, 851989, 851989,
		851991, 851992, 852002, 852014, 852016, 852016, 852019, 852019,
		852027, 852038, 852045, 852045, 852051, 852052, 852058, 852059,
		852061, 852062, 852070, 852070, 852078, 852078, 852084, 852085,
		852088, 852088, 852098, 852098, 852112, 852112, 852115, 852118,
		852120, 852120, 852124, 852124, 852141, 852141, 852152, 852154,
		852167, 852170, 852172, 852172, 852193, 852194, 852208, 852208,
		852236, 852236, 852251, 852251, 852257, 852457, 852460, 852465,
		852468, 852468, 852471, 852472, 852475, 852477, 852492, 852492,
		852498, 852498, 852510, 852510, 852518, 852519, 852530, 852530,
		852535, 852535, 852537, 852538, 852557, 852559, 852567, 852567,
		852575, 852575, 852582, 852582, 852584, 852584, 852606, 852629,
		852631, 852650, 852653, 852655, 852659, 852661, 852666, 852666,
		852673, 852214008 };
	// Measured on 1.29: OrderId2String gives null for the ids of these ranges.
	private static final int[] SCRIPT_NO_STRING_IDS = {
		851976, 851976, 852002, 852013, 852051, 852052, 852141, 852141,
		852257, 852279, 852281, 852288, 852471, 852471, 852608, 852616,
		852618, 852619, 852621, 852625, 852627, 852628, 852674, 852675 };

	private static boolean inRanges(final int[] ranges, final int id) {
		for (int i = 0; i < ranges.length; i += 2) {
			if ((id >= ranges[i]) && (id <= ranges[i + 1])) {
				return true;
			}
		}
		return false;
	}

	/** The last id the 1.29 table has a string for; the ids after it belong to newer games. */
	public static final int LAST_ORDER_ID_1_29 = 852672;

	/** Whether a script can name the order: the game gives no name for ids like the item orders. */
	public static boolean hasScriptName(final int orderId) {
		return !inRanges(SCRIPT_UNNAMED_IDS, orderId);
	}

	/**
	 * Whether the name is one of a newer game's: a built-in name with an id past the 1.29 table, which a script can
	 * use only when the loaded data has an ability that names it (1.29 data has none).
	 */
	public static boolean isNewerThan129(final String orderString) {
		return getOrderId(orderString) > LAST_ORDER_ID_1_29;
	}

	/** The string OrderId2String gives for a built-in id, null where the game has none. */
	public static String getScriptString(final int orderId) {
		return inRanges(SCRIPT_NO_STRING_IDS, orderId) ? null : getStringFromOrderId(orderId);
	}

	public static int getOrderId(final String orderIdString) {
		if (orderIdString == null) {
			return 0;
		}
		final Integer orderId = stringToOrderId.get(foldScriptName(orderIdString));
		if (orderId == null) {
			return 0;
		}
		return orderId;
	}

	/** A name the game has no built-in order id for; the lookup is exact apart from the case, as for the built-in names. */
	public static boolean isBuiltInName(final String orderString) {
		return (orderString != null) && stringToOrderId.containsKey(foldScriptName(orderString));
	}

	/**
	 * The game folds only the letters a to z when it looks a script's order name up, so other letters keep their case
	 * (a name with one never matches a built-in one).
	 */
	private static String foldScriptName(final String name) {
		for (int i = 0; i < name.length(); i++) {
			final char c = name.charAt(i);
			if ((c >= 'A') && (c <= 'Z')) {
				final char[] folded = name.toCharArray();
				for (int k = i; k < folded.length; k++) {
					if ((folded[k] >= 'A') && (folded[k] <= 'Z')) {
						folded[k] = (char) (folded[k] + ('a' - 'A'));
					}
				}
				return new String(folded);
			}
		}
		return name;
	}

	/**
	 * The name of a map's own order (an ability's order string field), or null when the field is empty or holds a
	 * built-in name. Field values come out of text files and may carry line ends.
	 */
	public static String customOrderName(final String fieldValue) {
		if (fieldValue == null) {
			return null;
		}
		final String name = fieldValue.trim().toLowerCase(Locale.ROOT);
		if (name.isEmpty() || stringToOrderId.containsKey(name)) {
			return null;
		}
		return name;
	}

	/**
	 * The id a map's own order name has in every game, so that an ability can know its id from its data alone. It
	 * stays above the built-in ids.
	 */
	public static int customOrderId(final String customOrderName) {
		int hash = 0x811C9DC5;
		for (int i = 0; i < customOrderName.length(); i++) {
			hash = (hash ^ customOrderName.charAt(i)) * 0x01000193;
		}
		return 0x40000000 | (hash & 0x3FFFFFFF);
	}

	/** The id of the order that an ability's data names; the given one when it names none. */
	public static int getFieldOrderId(final String fieldValue, final int defaultOrderId) {
		// How the data files write that there is none.
		if ((fieldValue == null) || "_".equals(fieldValue.trim())) {
			return defaultOrderId;
		}
		final String customName = customOrderName(fieldValue);
		if (customName != null) {
			return customOrderId(customName);
		}
		final int builtIn = getOrderId(fieldValue.trim());
		return builtIn == 0 ? defaultOrderId : builtIn;
	}

	public static String getStringFromOrderId(final Integer orderId) {
		final String name = orderIdToString.get(orderId);
		// "_" names are placeholders for ids the game has no string for (1.29 OrderId2String gives null)
		if ((name != null) && name.startsWith("_")) {
			return null;
		}
		return name;
	}
}
