package com.etheller.interpreter.ast.scope;

import com.etheller.interpreter.ast.execution.instruction.JassInstruction;
import com.etheller.interpreter.ast.execution.instruction.JoinedInstructions;

/** The instructions of a program, and what the interpreter runs for them. */
final class InstructionList extends SharedPrefixList<JassInstruction> {
	private static final int PAGE_BITS = 8;
	private static final int PAGE_SIZE = 1 << PAGE_BITS;

	private final JassInstruction[][] noPages = new JassInstruction[0][];
	/**
	 * What runs at each place, joined where instructions can be; made for a page once a thread comes to it, as a game
	 * runs little of its scripts. Dropped when the program changes.
	 */
	private JassInstruction[][] pages;
	private boolean joining = true;

	InstructionList() {
		this.pages = this.noPages;
	}

	JassInstruction running(final int place) {
		final JassInstruction[][] pages = this.pages;
		final int page = place >>> PAGE_BITS;
		if ((page < pages.length) && (pages[page] != null)) {
			return pages[page][place & (PAGE_SIZE - 1)];
		}
		return makePage(place);
	}

	private JassInstruction makePage(final int place) {
		// a place outside the program fails here as it does in any list
		get(place);
		if (this.pages == this.noPages) {
			this.pages = new JassInstruction[((size() - 1) >>> PAGE_BITS) + 1][];
		}
		final int page = place >>> PAGE_BITS;
		final int start = page << PAGE_BITS;
		final JassInstruction[] made = new JassInstruction[Math.min(PAGE_SIZE, size() - start)];
		for (int i = 0; i < made.length; i++) {
			made[i] = this.joining ? JoinedInstructions.at(this, start + i) : get(start + i);
		}
		this.pages[page] = made;
		return made[place - start];
	}

	/** Off to compare what a script does with and without joined instructions. */
	void setJoining(final boolean joining) {
		this.joining = joining;
		this.pages = this.noPages;
	}

	@Override
	public boolean add(final JassInstruction element) {
		this.pages = this.noPages;
		return super.add(element);
	}

	@Override
	public JassInstruction set(final int index, final JassInstruction element) {
		this.pages = this.noPages;
		return super.set(index, element);
	}

	@Override
	void shareFrom(final SharedPrefixList<JassInstruction> other) {
		this.pages = this.noPages;
		super.shareFrom(other);
	}
}
