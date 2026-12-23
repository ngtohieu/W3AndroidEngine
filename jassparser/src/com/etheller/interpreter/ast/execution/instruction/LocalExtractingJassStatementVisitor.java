package com.etheller.interpreter.ast.execution.instruction;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.debug.DebuggingJassStatement;
import com.etheller.interpreter.ast.statement.JassArrayedAssignmentStatement;
import com.etheller.interpreter.ast.statement.JassCallExpressionStatement;
import com.etheller.interpreter.ast.statement.JassCallStatement;
import com.etheller.interpreter.ast.statement.JassDoNothingStatement;
import com.etheller.interpreter.ast.statement.JassExitWhenStatement;
import com.etheller.interpreter.ast.statement.JassGlobalDefinitionStatement;
import com.etheller.interpreter.ast.statement.JassGlobalStatement;
import com.etheller.interpreter.ast.statement.JassIfElseIfStatement;
import com.etheller.interpreter.ast.statement.JassIfElseStatement;
import com.etheller.interpreter.ast.statement.JassIfStatement;
import com.etheller.interpreter.ast.statement.JassLocalDefinitionStatement;
import com.etheller.interpreter.ast.statement.JassLocalStatement;
import com.etheller.interpreter.ast.statement.JassLoopStatement;
import com.etheller.interpreter.ast.statement.JassReturnNothingStatement;
import com.etheller.interpreter.ast.statement.JassReturnStatement;
import com.etheller.interpreter.ast.statement.JassSetMemberStatement;
import com.etheller.interpreter.ast.statement.JassSetStatement;
import com.etheller.interpreter.ast.statement.JassStatement;
import com.etheller.interpreter.ast.statement.JassStatementVisitor;
import com.etheller.interpreter.ast.statement.JassThrowStatement;

public class LocalExtractingJassStatementVisitor implements JassStatementVisitor<JassStatement> {
	private final List<JassStatement> extractedLocals = new ArrayList<>();

	@Override
	public JassStatement visit(JassArrayedAssignmentStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassCallExpressionStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassCallStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassDoNothingStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassExitWhenStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassIfElseIfStatement statement) {
		final JassStatement newElseIfTail = statement.getElseifTail().accept(this);
		final List<JassStatement> newThenStatements = visitAll(statement.getThenStatements());
		if ((newElseIfTail == statement.getElseifTail()) && (newThenStatements == statement.getThenStatements())) {
			return statement;
		}
		if (newElseIfTail == null) {
			return new JassIfStatement(statement.getCondition(), newThenStatements);
		}
		return new JassIfElseIfStatement(statement.getCondition(), newThenStatements, newElseIfTail);
	}

	/** @return the same list if it holds no locals */
	public List<JassStatement> visitAll(List<JassStatement> statements) {
		List<JassStatement> newStatements = null;
		int index = 0;
		for (final JassStatement statement : statements) {
			final JassStatement newStatement = statement.accept(this);
			if ((newStatements == null) && (newStatement != statement)) {
				newStatements = new ArrayList<>(statements.size());
				newStatements.addAll(statements.subList(0, index));
			}
			if ((newStatements != null) && (newStatement != null)) {
				newStatements.add(newStatement);
			}
			index++;
		}
		return newStatements == null ? statements : newStatements;
	}

	@Override
	public JassStatement visit(JassIfElseStatement statement) {
		final List<JassStatement> thenStatements = visitAll(statement.getThenStatements());
		final List<JassStatement> elseStatements = visitAll(statement.getElseStatements());
		if ((thenStatements == statement.getThenStatements()) && (elseStatements == statement.getElseStatements())) {
			return statement;
		}
		return new JassIfElseStatement(statement.getCondition(), thenStatements, elseStatements);
	}

	@Override
	public JassStatement visit(JassIfStatement statement) {
		final List<JassStatement> thenStatements = visitAll(statement.getThenStatements());
		return thenStatements == statement.getThenStatements() ? statement
				: new JassIfStatement(statement.getCondition(), thenStatements);
	}

	@Override
	public JassStatement visit(JassLocalDefinitionStatement statement) {
		this.extractedLocals.add(new JassLocalStatement(statement.getIdentifier(), statement.getType()));
		return new JassSetStatement(statement.getIdentifier(), statement.getExpression());
	}

	@Override
	public JassStatement visit(JassLocalStatement statement) {
		this.extractedLocals.add(statement);
		return null;
	}

	@Override
	public JassStatement visit(JassLoopStatement statement) {
		final List<JassStatement> statements = visitAll(statement.getStatements());
		return statements == statement.getStatements() ? statement : new JassLoopStatement(statements);
	}

	@Override
	public JassStatement visit(JassReturnNothingStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassReturnStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassSetStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassSetMemberStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(DebuggingJassStatement statement) {
		final JassStatement newStatement = statement.getDelegate().accept(this);
		return newStatement == statement.getDelegate() ? statement
				: new DebuggingJassStatement(statement.getLineNo(), newStatement);
	}

	@Override
	public JassStatement visit(JassGlobalDefinitionStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassGlobalStatement statement) {
		return statement;
	}

	@Override
	public JassStatement visit(JassThrowStatement statement) {
		return statement;
	}

	public List<JassStatement> getExtractedLocals() {
		return this.extractedLocals;
	}
}
