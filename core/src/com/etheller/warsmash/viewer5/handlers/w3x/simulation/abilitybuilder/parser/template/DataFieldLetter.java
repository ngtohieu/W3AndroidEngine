package com.etheller.warsmash.viewer5.handlers.w3x.simulation.abilitybuilder.parser.template;

import com.etheller.interpreter.ast.util.CHandle;

public enum DataFieldLetter implements CHandle {
	A(0),
	B(1),
	C(2),
	D(3),
	E(4),
	F(5),
	G(6),
	H(7),
	I(8),
	J(9),
	K(10),
	L(11),
	M(12),
	N(13),
	O(14),
	P(15),
	Q(16),
	R(17),
	S(18),
	T(19);

	private int index;

	DataFieldLetter(int index) {
		this.index = index;
	}
	
	public int getIndex() {
		return index;
	}

	@Override
	public int getHandleId() {
		return ordinal();
	}
	
	public static final DataFieldLetter[] VALUES = values();
}
