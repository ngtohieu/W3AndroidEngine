package com.etheller.warsmash.parsers.lua;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.etheller.interpreter.ast.util.JassNumbers;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.util.JassStrings;

/**
 * Turns the functions and globals of blizzard.j into Lua, because the game data has no Lua version of it. The Lua
 * script of a map calls these functions as it calls natives (PolledWait, CreateNUnitsAtLoc, the bj_ variables), so
 * they have to be Lua: a wait in one of them suspends the Lua function that called it.
 * <p>
 * It reads the JASS text with a small parser of its own: the program needs the types of the expressions (integer
 * division, string concatenation, integers that are used as reals), which the engine's syntax tree does not keep.
 * The natives and constants come from common.j; they are not written out, the engine provides them.
 */
public final class JassToLuaTranspiler {
	/**
	 * The Lua helpers every output needs. The arithmetic of reals comes from the engine as the arguments of the chunk:
	 * the game's globals have no such functions, and scripts that look through the globals find none.
	 */
	private static final String PRELUDE = String.join("\n",
			"local __ra, __rs, __rm, __rd, __req, __i2r, __href, __hkeep, __stop, __heq, __changed = ...",
			"local function __i32(x)",
			"  return ((x + 0x80000000) & 0xFFFFFFFF) - 0x80000000",
			"end",
			"local function __idiv(a, b)",
			"  local q = a // b",
			"  if q < 0 and q * b ~= a then q = q + 1 end",
			"  return q",
			"end",
			"");
	/**
	 * What a map's own script needs besides: the value of a variable that was never set, which ends the thread that
	 * reads it; the join of two texts, null when both are; arrays that drop what is written outside them.
	 */
	private static final String MAP_PRELUDE = String.join("\n",
			"local __u = {}",
			"local function __cat(a, b)",
			"  if a == nil then return b end",
			"  if b == nil then return a end",
			"  return a .. b",
			"end",
			"local function __arrays(default)",
			"  local setmetatable, rawset = setmetatable, rawset",
			"  local meta = {__newindex = function(t, i, v) if i >= 0 and i < " + JassSettings.MAX_ARRAY_SIZE
					+ " then rawset(t, i, v) end end}",
			"  if default ~= nil then meta.__index = function() return default end end",
			"  return function() return setmetatable({}, meta) end",
			"end",
			"local __ai, __ar, __ab, __ah = __arrays(0), __arrays(0.0), __arrays(false), __arrays(nil)",
			"");

	/** True for a script this transpiler wrote, which takes the arithmetic of reals as the arguments of its chunk. */
	public static boolean isWritten(final byte[] script) {
		// scripts written before the handle counting took two more arguments are still recognized
		final byte[] start = "local __ra, __rs, __rm, __rd, __req, __i2r".getBytes(StandardCharsets.UTF_8);
		return (script.length >= start.length) && Arrays.equals(Arrays.copyOf(script, start.length), start);
	}

	private static final Set<String> LUA_WORDS = new HashSet<>(
			Arrays.asList("break", "do", "end", "for", "goto", "in", "nil", "repeat", "until", "while"));

	/** The value of a variable that was never set. */
	private static final String UNSET = "__u";

	private enum Kind {
		IDENT, INT, REAL, STRING, RAWCODE, OP, NEWLINE, EOF
	}

	private static final class Token {
		final Kind kind;
		final String text;
		final int line;

		Token(final Kind kind, final String text, final int line) {
			this.kind = kind;
			this.text = text;
			this.line = line;
		}

		@Override
		public String toString() {
			return this.kind + "(" + this.text + ")@" + this.line;
		}
	}

	public static final class TranspileException extends RuntimeException {
		TranspileException(final String message) {
			super(message);
		}
	}

	// --- syntax tree

	private abstract static class Expression {
	}

	private static final class Literal extends Expression {
		final Kind kind;
		final String text;

		Literal(final Kind kind, final String text) {
			this.kind = kind;
			this.text = text;
		}
	}

	private static final class Word extends Expression {
		final String text; // true, false, null

		Word(final String text) {
			this.text = text;
		}
	}

	private static final class Name extends Expression {
		final String id;

		Name(final String id) {
			this.id = id;
		}
	}

	private static final class Index extends Expression {
		final String id;
		final Expression index;

		Index(final String id, final Expression index) {
			this.id = id;
			this.index = index;
		}
	}

	private static final class Call extends Expression {
		final String id;
		final List<Expression> arguments;

		Call(final String id, final List<Expression> arguments) {
			this.id = id;
			this.arguments = arguments;
		}
	}

	private static final class FunctionRef extends Expression {
		final String id;

		FunctionRef(final String id) {
			this.id = id;
		}
	}

	private static final class Binary extends Expression {
		final String op;
		final Expression left;
		final Expression right;

		Binary(final String op, final Expression left, final Expression right) {
			this.op = op;
			this.left = left;
			this.right = right;
		}
	}

	private static final class Unary extends Expression {
		final String op;
		final Expression operand;

		Unary(final String op, final Expression operand) {
			this.op = op;
			this.operand = operand;
		}
	}

	private abstract static class Statement {
	}

	private static final class Local extends Statement {
		final String type;
		final String id;
		final boolean array;
		final Expression init;

		Local(final String type, final String id, final boolean array, final Expression init) {
			this.type = type;
			this.id = id;
			this.array = array;
			this.init = init;
		}
	}

	private static final class Set_ extends Statement {
		final String id;
		final Expression index;
		final Expression value;

		Set_(final String id, final Expression index, final Expression value) {
			this.id = id;
			this.index = index;
			this.value = value;
		}
	}

	private static final class CallStatement extends Statement {
		final Call call;

		CallStatement(final Call call) {
			this.call = call;
		}
	}

	private static final class If extends Statement {
		final List<Expression> conditions = new ArrayList<>();
		final List<List<Statement>> branches = new ArrayList<>();
		List<Statement> otherwise;
	}

	private static final class Loop extends Statement {
		final List<Statement> body;

		Loop(final List<Statement> body) {
			this.body = body;
		}
	}

	private static final class ExitWhen extends Statement {
		final Expression condition;

		ExitWhen(final Expression condition) {
			this.condition = condition;
		}
	}

	private static final class Return extends Statement {
		final Expression value;

		Return(final Expression value) {
			this.value = value;
		}
	}

	private static final class Function {
		final String name;

		Function(final String name) {
			this.name = name;
		}

		final List<String> parameterTypes = new ArrayList<>();
		final List<String> parameterNames = new ArrayList<>();
		String returnType = "nothing";
		final List<Statement> body = new ArrayList<>();
	}

	private static final class GlobalVariable {
		final String type;
		final String id;
		final boolean array;
		final Expression init;

		GlobalVariable(final String type, final String id, final boolean array, final Expression init) {
			this.type = type;
			this.id = id;
			this.array = array;
			this.init = init;
		}
	}

	/** What a file declares. */
	private static final class Unit {
		final List<Function> functions = new ArrayList<>();
		final List<GlobalVariable> globals = new ArrayList<>();
		/** The natives, with the same shape as functions that have no body. */
		final List<Function> natives = new ArrayList<>();
		/** The type each type extends. */
		final Map<String, String> types = new HashMap<>();
	}

	// --- lexer

	private static List<Token> lex(final String text) {
		final List<Token> tokens = new ArrayList<>();
		int line = 1;
		final int length = text.length();
		int i = 0;
		while (i < length) {
			final char c = text.charAt(i);
			if (c == '\n') {
				tokens.add(new Token(Kind.NEWLINE, "\n", line));
				line++;
				i++;
			}
			else if ((c == ' ') || (c == '\t') || (c == '\r') || (c == '﻿')) {
				i++;
			}
			else if ((c == '/') && (i + 1 < length) && (text.charAt(i + 1) == '/')) {
				while ((i < length) && (text.charAt(i) != '\n')) {
					i++;
				}
			}
			else if ((c == '/') && (i + 1 < length) && (text.charAt(i + 1) == '*')) {
				final int end = text.indexOf("*/", i + 2);
				for (final int stop = end < 0 ? length : end + 2; i < stop; i++) {
					line += text.charAt(i) == '\n' ? 1 : 0;
				}
			}
			else if (Character.isLetter(c) || (c == '_')) {
				final int start = i;
				while ((i < length) && (Character.isLetterOrDigit(text.charAt(i)) || (text.charAt(i) == '_'))) {
					i++;
				}
				tokens.add(new Token(Kind.IDENT, text.substring(start, i), line));
			}
			else if (Character.isDigit(c) || ((c == '.') && (i + 1 < length) && Character.isDigit(text.charAt(i + 1)))
					|| ((c == '$') && (i + 1 < length) && (Character.digit(text.charAt(i + 1), 16) >= 0))) {
				final int start = i;
				if (c == '$') {
					i++;
					while ((i < length) && (Character.digit(text.charAt(i), 16) >= 0)) {
						i++;
					}
					tokens.add(new Token(Kind.INT, "0x" + text.substring(start + 1, i), line));
				}
				else if ((c == '0') && (i + 1 < length) && ((text.charAt(i + 1) == 'x') || (text.charAt(i + 1) == 'X'))) {
					i += 2;
					while ((i < length) && (Character.digit(text.charAt(i), 16) >= 0)) {
						i++;
					}
					tokens.add(new Token(Kind.INT, text.substring(start, i), line));
				}
				else {
					boolean real = false;
					while ((i < length) && (Character.isDigit(text.charAt(i)) || (text.charAt(i) == '.'))) {
						real |= text.charAt(i) == '.';
						i++;
					}
					tokens.add(new Token(real ? Kind.REAL : Kind.INT, text.substring(start, i), line));
				}
			}
			else if (c == '"') {
				final StringBuilder value = new StringBuilder();
				i++;
				while ((i < length) && (text.charAt(i) != '"')) {
					char d = text.charAt(i);
					if ((d == '\\') && (i + 1 < length)) {
						i++;
						d = text.charAt(i);
						value.append(escaped(d));
					}
					else {
						if (d == '\n') {
							line++;
						}
						value.append(d);
					}
					i++;
				}
				i++;
				tokens.add(new Token(Kind.STRING, value.toString(), line));
			}
			else if (c == '\'') {
				final int start = ++i;
				while ((i < length) && (text.charAt(i) != '\'')) {
					i += text.charAt(i) == '\\' ? 2 : 1;
				}
				tokens.add(new Token(Kind.RAWCODE, text.substring(start, i), line));
				i++;
			}
			else {
				final String two = i + 1 < length ? text.substring(i, i + 2) : "";
				if (two.equals("==") || two.equals("!=") || two.equals("<=") || two.equals(">=")) {
					tokens.add(new Token(Kind.OP, two, line));
					i += 2;
				}
				else {
					tokens.add(new Token(Kind.OP, String.valueOf(c), line));
					i++;
				}
			}
		}
		tokens.add(new Token(Kind.NEWLINE, "\n", line));
		tokens.add(new Token(Kind.EOF, "", line));
		return tokens;
	}

	/** What a letter after a backslash stands for, in a text and in a rawcode. */
	private static char escaped(final char c) {
		switch (c) {
		case 'n':
			return '\n';
		case 'r':
			return '\r';
		case 't':
			return '\t';
		case 'b':
			return '\b';
		case 'f':
			return '\f';
		default:
			return c;
		}
	}

	// --- parser

	private static final class Parser {
		private final List<Token> tokens;
		private int position;

		Parser(final List<Token> tokens) {
			this.tokens = tokens;
		}

		private Token peek() {
			return this.tokens.get(this.position);
		}

		private Token next() {
			return this.tokens.get(this.position++);
		}

		private boolean isWord(final String word) {
			final Token token = peek();
			return (token.kind == Kind.IDENT) && token.text.equals(word);
		}

		private boolean isOp(final String op) {
			final Token token = peek();
			return (token.kind == Kind.OP) && token.text.equals(op);
		}

		private TranspileException error(final String message) {
			return new TranspileException("line " + peek().line + ": " + message + " (at " + peek() + ")");
		}

		private void expectWord(final String word) {
			if (!isWord(word)) {
				throw error("expected " + word);
			}
			next();
		}

		private void expectOp(final String op) {
			if (!isOp(op)) {
				throw error("expected " + op);
			}
			next();
		}

		private String ident() {
			if (peek().kind != Kind.IDENT) {
				throw error("expected a name");
			}
			return next().text;
		}

		private void skipNewlines() {
			while (peek().kind == Kind.NEWLINE) {
				next();
			}
		}

		private void endOfLine() {
			if ((peek().kind != Kind.NEWLINE) && (peek().kind != Kind.EOF)) {
				throw error("expected the end of the line");
			}
			skipNewlines();
		}

		private void skipLine() {
			while ((peek().kind != Kind.NEWLINE) && (peek().kind != Kind.EOF)) {
				next();
			}
			skipNewlines();
		}

		Unit parseFile() {
			final Unit unit = new Unit();
			skipNewlines();
			while (peek().kind != Kind.EOF) {
				if (isWord("type")) {
					next();
					final String type = ident();
					expectWord("extends");
					unit.types.put(type, ident());
					skipLine();
				}
				else if (isWord("globals")) {
					skipLine();
					parseGlobals(unit);
				}
				else if (isWord("native") || (isWord("constant") && isWordAt(1, "native"))) {
					if (isWord("constant")) {
						next();
					}
					next();
					final Function function = parseSignature();
					unit.natives.add(function);
					endOfLine();
				}
				else if (isWord("function") || (isWord("constant") && isWordAt(1, "function"))) {
					if (isWord("constant")) {
						next();
					}
					next();
					final Function function = parseSignature();
					endOfLine();
					parseBlock(function.body, "endfunction");
					expectWord("endfunction");
					endOfLine();
					unit.functions.add(function);
				}
				else {
					throw error("unexpected text at the top of the file");
				}
			}
			return unit;
		}

		private boolean isWordAt(final int offset, final String word) {
			final Token token = this.tokens.get(this.position + offset);
			return (token.kind == Kind.IDENT) && token.text.equals(word);
		}

		private Function parseSignature() {
			final Function function = new Function(ident());
			expectWord("takes");
			if (isWord("nothing")) {
				next();
			}
			else {
				while (true) {
					function.parameterTypes.add(ident());
					function.parameterNames.add(ident());
					if (isOp(",")) {
						next();
					}
					else {
						break;
					}
				}
			}
			expectWord("returns");
			function.returnType = ident();
			return function;
		}

		private void parseGlobals(final Unit unit) {
			skipNewlines();
			while (!isWord("endglobals")) {
				if (isWord("constant")) {
					next();
				}
				final String type = ident();
				boolean array = false;
				if (isWord("array")) {
					next();
					array = true;
				}
				final String id = ident();
				Expression init = null;
				if (isOp("=")) {
					next();
					init = parseExpression();
				}
				endOfLine();
				unit.globals.add(new GlobalVariable(type, id, array, init));
			}
			next();
			endOfLine();
		}

		private void parseBlock(final List<Statement> body, final String... enders) {
			skipNewlines();
			while (true) {
				for (final String ender : enders) {
					if (isWord(ender)) {
						return;
					}
				}
				if (peek().kind == Kind.EOF) {
					throw error("the block does not end");
				}
				final Statement statement = parseStatement();
				if (statement != null) {
					body.add(statement);
				}
			}
		}

		private Statement parseStatement() {
			if (isWord("debug")) {
				skipLine();
				return null;
			}
			if (isWord("local")) {
				next();
				final String type = ident();
				boolean array = false;
				if (isWord("array")) {
					next();
					array = true;
				}
				final String id = ident();
				Expression init = null;
				if (isOp("=")) {
					next();
					init = parseExpression();
				}
				endOfLine();
				return new Local(type, id, array, init);
			}
			if (isWord("set")) {
				next();
				final String id = ident();
				Expression index = null;
				if (isOp("[")) {
					next();
					index = parseExpression();
					expectOp("]");
				}
				expectOp("=");
				final Expression value = parseExpression();
				endOfLine();
				return new Set_(id, index, value);
			}
			if (isWord("call")) {
				next();
				final String id = ident();
				expectOp("(");
				final List<Expression> arguments = parseArguments();
				endOfLine();
				return new CallStatement(new Call(id, arguments));
			}
			if (isWord("if")) {
				next();
				final If statement = new If();
				statement.conditions.add(parseExpression());
				expectWord("then");
				endOfLine();
				List<Statement> branch = new ArrayList<>();
				parseBlock(branch, "elseif", "else", "endif");
				statement.branches.add(branch);
				while (true) {
					if (isWord("elseif")) {
						next();
						statement.conditions.add(parseExpression());
						expectWord("then");
						endOfLine();
						branch = new ArrayList<>();
						parseBlock(branch, "elseif", "else", "endif");
						statement.branches.add(branch);
					}
					else if (isWord("else")) {
						next();
						endOfLine();
						statement.otherwise = new ArrayList<>();
						parseBlock(statement.otherwise, "endif");
					}
					else {
						break;
					}
				}
				expectWord("endif");
				endOfLine();
				return statement;
			}
			if (isWord("loop")) {
				next();
				endOfLine();
				final List<Statement> body = new ArrayList<>();
				parseBlock(body, "endloop");
				expectWord("endloop");
				endOfLine();
				return new Loop(body);
			}
			if (isWord("exitwhen")) {
				next();
				final Expression condition = parseExpression();
				endOfLine();
				return new ExitWhen(condition);
			}
			if (isWord("return")) {
				next();
				Expression value = null;
				if ((peek().kind != Kind.NEWLINE) && (peek().kind != Kind.EOF)) {
					value = parseExpression();
				}
				endOfLine();
				return new Return(value);
			}
			throw error("unknown statement");
		}

		private List<Expression> parseArguments() {
			final List<Expression> arguments = new ArrayList<>();
			if (isOp(")")) {
				next();
				return arguments;
			}
			while (true) {
				arguments.add(parseExpression());
				if (isOp(",")) {
					next();
				}
				else {
					break;
				}
			}
			expectOp(")");
			return arguments;
		}

		/** JASS reads "or" before "and": "a and b or c" is "a and (b or c)". */
		Expression parseExpression() {
			Expression left = parseOr();
			while (isWord("and")) {
				next();
				left = new Binary("and", left, parseOr());
			}
			return left;
		}

		private Expression parseOr() {
			Expression left = parseNot();
			while (isWord("or")) {
				next();
				left = new Binary("or", left, parseNot());
			}
			return left;
		}

		private Expression parseNot() {
			if (isWord("not")) {
				next();
				return new Unary("not", parseNot());
			}
			return parseComparison();
		}

		private Expression parseComparison() {
			Expression left = parseSum();
			while (isOp("==") || isOp("!=") || isOp("<") || isOp(">") || isOp("<=") || isOp(">=")) {
				final String op = next().text;
				left = new Binary(op, left, parseSum());
			}
			return left;
		}

		private Expression parseSum() {
			Expression left = parseProduct();
			while (isOp("+") || isOp("-")) {
				final String op = next().text;
				left = new Binary(op, left, parseProduct());
			}
			return left;
		}

		private Expression parseProduct() {
			Expression left = parseUnary();
			while (isOp("*") || isOp("/")) {
				final String op = next().text;
				left = new Binary(op, left, parseUnary());
			}
			return left;
		}

		private Expression parseUnary() {
			if (isOp("-")) {
				next();
				return new Unary("-", parseUnary());
			}
			if (isOp("+")) {
				next();
				return parseUnary();
			}
			return parsePrimary();
		}

		private Expression parsePrimary() {
			final Token token = peek();
			switch (token.kind) {
			case INT:
			case REAL:
			case STRING:
			case RAWCODE:
				next();
				return new Literal(token.kind, token.text);
			case OP:
				if (token.text.equals("(")) {
					next();
					final Expression inner = parseExpression();
					expectOp(")");
					return inner;
				}
				throw error("unexpected operator");
			case IDENT:
				next();
				if (token.text.equals("true") || token.text.equals("false") || token.text.equals("null")) {
					return new Word(token.text);
				}
				if (token.text.equals("function")) {
					return new FunctionRef(ident());
				}
				if (isOp("(")) {
					next();
					return new Call(token.text, parseArguments());
				}
				if (isOp("[")) {
					next();
					final Expression index = parseExpression();
					expectOp("]");
					return new Index(token.text, index);
				}
				return new Name(token.text);
			default:
				throw error("expected an expression");
			}
		}
	}

	// --- code generation

	private static final class Typed {
		final String code;
		final String type;
		/** A text that is known not to be null. */
		final boolean isSet;

		Typed(final String code, final String type) {
			this(code, type, false);
		}

		Typed(final String code, final String type, final boolean isSet) {
			this.code = code;
			this.type = type;
			this.isSet = isSet;
		}
	}

	private final Map<String, Function> signatures = new HashMap<>();
	private final Map<String, String> globalTypes = new HashMap<>();
	private final Map<String, Boolean> globalArrays = new HashMap<>();
	private Map<String, String> localTypes = new HashMap<>();
	private Map<String, Boolean> localArrays = new HashMap<>();
	/** The handle variables the locals of the function being written declare; 1.29 keeps the ids they point at. */
	private List<String> handleLocals = new ArrayList<>();
	private final Set<String> parameterNames = new HashSet<>();
	/** Lua has room for 200 locals in a function; one with more than this many keeps them in a table. */
	private static final int MOST_LOCALS = 150;
	private static final int MOST_ARGUMENTS = 100;
	private boolean localsInTable;
	private Function current;
	/**
	 * Whether everything is JASS, blizzard.j and the map's script: what a variable without a value, a null text or an
	 * index outside an array does is then as in JASS. A script written in Lua calls blizzard.j by the rules of Lua.
	 */
	private boolean mapInJass;
	/** The enum types and what they extend: the game keeps them as numbers, and the first of them equals null. */
	private final Set<String> enumTypes = new HashSet<>();
	/** The globals declared without a value, which reads have to ask about. */
	private final Set<String> unsetGlobals = new HashSet<>();
	/** The globals whose changes a trigger may wait for; null when that can be any of them. */
	private Set<String> watchedGlobals = new HashSet<>();
	/** The variables declared without a value that may be read without one still, at the statement being written. */
	private Set<String> unset = new HashSet<>();
	/** What may be unset after the loops being written: what may be at one of their exits. */
	private final java.util.ArrayDeque<Set<String>> loopExits = new java.util.ArrayDeque<>();
	private final StringBuilder out = new StringBuilder();

	private JassToLuaTranspiler() {
	}

	/**
	 * @param commonJ the declarations of the natives and constants, which are not written out
	 * @param blizzardJ the functions and variables to write out as Lua
	 * @return the Lua text
	 * @throws TranspileException if a file has a syntax this does not know
	 */
	public static String transpile(final String commonJ, final String blizzardJ) {
		return transpile(commonJ, blizzardJ, null);
	}

	/**
	 * @param commonJ the declarations of the natives and constants, which are not written out
	 * @param blizzardJ the declarations of blizzard.j; written out as Lua only when there is no map script
	 * @param mapJ the map's own JASS script to write out as Lua, or null
	 * @return the Lua text
	 * @throws TranspileException if a file has a syntax this does not know
	 */
	public static String transpile(final String commonJ, final String blizzardJ, final String mapJ) {
		return transpile(commonJ, blizzardJ, mapJ, mapJ != null);
	}

	/** Writes out blizzard.j for a map whose script is JASS that was written out as Lua. */
	public static String transpileForJassMap(final String commonJ, final String blizzardJ) {
		return transpile(commonJ, blizzardJ, null, true);
	}

	private static String transpile(final String commonJ, final String blizzardJ, final String mapJ,
			final boolean mapInJass) {
		final Unit common = new Parser(lex(commonJ)).parseFile();
		final Unit blizzard = new Parser(lex(blizzardJ)).parseFile();
		final Unit map = mapJ == null ? null : new Parser(lex(mapJ)).parseFile();
		final JassToLuaTranspiler transpiler = new JassToLuaTranspiler();
		transpiler.mapInJass = mapInJass;
		for (final Function function : common.natives) {
			transpiler.signatures.put(function.name, function);
		}
		for (final GlobalVariable global : common.globals) {
			transpiler.globalTypes.put(global.id, global.type);
			transpiler.globalArrays.put(global.id, global.array);
		}
		for (final Unit unit : map == null ? new Unit[] { blizzard } : new Unit[] { blizzard, map }) {
			for (final Function function : unit.natives) {
				transpiler.signatures.put(function.name, function);
			}
			for (final Function function : unit.functions) {
				transpiler.signatures.put(function.name, function);
			}
			for (final GlobalVariable global : unit.globals) {
				transpiler.globalTypes.put(global.id, global.type);
				transpiler.globalArrays.put(global.id, global.array);
			}
		}
		final Unit written = map == null ? blizzard : map;
		transpiler.out.append(PRELUDE);
		if (mapInJass) {
			transpiler.out.append(MAP_PRELUDE);
			for (final Function function : common.natives) {
				if (function.name.startsWith("Convert")) {
					for (String type = function.returnType; type != null; type = common.types.get(type)) {
						transpiler.enumTypes.add(type);
					}
				}
			}
			for (final GlobalVariable global : written.globals) {
				if ((global.init == null) && !global.array) {
					transpiler.unsetGlobals.add(global.id);
				}
			}
			for (final Function function : written.functions) {
				transpiler.watch(function.body);
			}
		}
		// The variables start with calls of functions that are written further down: the functions come first.
		for (final Function function : written.functions) {
			transpiler.writeFunction(function);
			if (LUA_WORDS.contains(function.name)) {
				// ExecuteFunc finds a function by its name in the script.
				transpiler.out.append("_G[\"").append(function.name).append("\"] = ").append(lua(function.name)).append('\n');
			}
		}
		transpiler.writesBlizzard = map == null;
		if (map != null) {
			transpiler.writeZeros(written.globals);
		}
		for (final GlobalVariable global : written.globals) {
			if ((map == null) || ((global.init != null) && !global.array)) {
				transpiler.writeGlobal(global);
			}
		}
		return transpiler.out.toString();
	}

	/** Writes a JASS script as Lua: common.j, blizzard.j, the script and the output file. */
	public static void main(final String[] args) throws java.io.IOException {
		if (args.length != 4) {
			System.err.println("usage: JassToLuaTranspiler <common.j> <blizzard.j> <script.j> <out.lua>");
			System.exit(2);
		}
		final java.nio.file.Path[] in = new java.nio.file.Path[3];
		final String[] text = new String[3];
		for (int i = 0; i < 3; i++) {
			in[i] = java.nio.file.Paths.get(args[i]);
			text[i] = new String(java.nio.file.Files.readAllBytes(in[i]), java.nio.charset.StandardCharsets.UTF_8);
		}
		java.nio.file.Files.write(java.nio.file.Paths.get(args[3]),
				transpile(text[0], text[1], text[2]).getBytes(java.nio.charset.StandardCharsets.UTF_8));
	}

	/** Notes the names of the variables that triggers wait for. */
	private void watch(final Object part) {
		if (part instanceof List) {
			for (final Object one : (List<?>) part) {
				watch(one);
			}
		}
		else if (part instanceof Call) {
			final Call call = (Call) part;
			if (call.id.equals("TriggerRegisterVariableEvent") && (call.arguments.size() > 1)
					&& (this.watchedGlobals != null)) {
				final Expression name = call.arguments.get(1);
				if ((name instanceof Literal) && (((Literal) name).kind == Kind.STRING)) {
					this.watchedGlobals.add(((Literal) name).text);
				}
				else {
					this.watchedGlobals = null;
				}
			}
			watch(call.arguments);
		}
		else if (part instanceof CallStatement) {
			watch(((CallStatement) part).call);
		}
		else if (part instanceof Set_) {
			watch(((Set_) part).value);
		}
		else if (part instanceof Local) {
			watch(((Local) part).init);
		}
		else if (part instanceof Return) {
			watch(((Return) part).value);
		}
		else if (part instanceof Loop) {
			watch(((Loop) part).body);
		}
		else if (part instanceof If) {
			watch(((If) part).branches);
			watch(((If) part).otherwise);
		}
	}

	private boolean isWatched(final String global, final String type) {
		return this.mapInJass && isNumber(type)
				&& ((this.watchedGlobals == null) || this.watchedGlobals.contains(global));
	}

	private static String lua(final String id) {
		return LUA_WORDS.contains(id) ? id + "_" : id;
	}

	private String startingValue(final String type, final boolean array) {
		if (this.mapInJass) {
			if (!array) {
				return UNSET;
			}
			switch (type) {
			case "integer":
				return "__ai()";
			case "real":
				return "__ar()";
			case "boolean":
				return "__ab()";
			default:
				return "__ah()";
			}
		}
		return defaultValue(type, array);
	}

	private static String defaultValue(final String type, final boolean array) {
		if (array) {
			final String element = defaultValue(type, false);
			return "nil".equals(element) ? "{}" : "__jarray(" + element + ")";
		}
		switch (type) {
		case "integer":
			return "0";
		case "real":
			return "0.0";
		case "boolean":
			return "false";
		default:
			return "nil";
		}
	}

	private boolean writesBlizzard;

	/**
	 * All variables are there before the first of their values is worked out: where one
	 * fails, the ones after it keep their zeros.
	 */
	private void writeZeros(final List<GlobalVariable> globals) {
		for (final GlobalVariable global : globals) {
			final String value = (global.init == null) || global.array ? startingValue(global.type, global.array)
					: defaultValue(global.type, false);
			if (!"nil".equals(value)) {
				this.out.append(lua(global.id)).append(" = ").append(value).append('\n');
			}
		}
	}

	private void writeGlobal(final GlobalVariable global) {
		final String value;
		if ((global.init == null) || global.array) {
			value = startingValue(global.type, global.array);
		}
		else {
			this.current = null;
			this.localTypes = new HashMap<>();
			this.localArrays = new HashMap<>();
			this.unset = new HashSet<>(this.unsetGlobals);
			value = coerce(expression(global.init), global.type);
		}
		final String name = lua(global.id);
		if (this.writesBlizzard && !global.array && !"nil".equals(value) && isHandleType(global.type)) {
			// The engine has run blizzard.j for JASS already and gave these to the script; making them again would
			// take handle ids the original game never takes.
			this.out.append("if ").append(name).append(" == nil then ").append(name).append(" = ").append(value)
					.append(" end\n");
			return;
		}
		this.out.append(name).append(" = ").append(value).append('\n');
	}

	private static boolean isHandleType(final String type) {
		switch (type) {
		case "integer":
		case "real":
		case "boolean":
		case "string":
		case "code":
			return false;
		default:
			return true;
		}
	}

	private void writeFunction(final Function function) {
		this.current = function;
		this.localTypes = new HashMap<>();
		this.localArrays = new HashMap<>();
		this.unset = new HashSet<>(this.unsetGlobals);
		this.out.append("function ").append(lua(function.name)).append('(');
		for (int i = 0; i < function.parameterNames.size(); i++) {
			if (i > 0) {
				this.out.append(", ");
			}
			final String name = function.parameterNames.get(i);
			this.out.append(lua(name));
			this.localTypes.put(name, function.parameterTypes.get(i));
			this.localArrays.put(name, false);
		}
		this.out.append(")\n");
		this.parameterNames.clear();
		this.parameterNames.addAll(function.parameterNames);
		this.handleLocals = new ArrayList<>();
		int count = function.parameterNames.size();
		for (final Statement statement : function.body) {
			if (statement instanceof Local) {
				final Local local = (Local) statement;
				count++;
				if (!local.array && isHandleType(local.type)) {
					this.handleLocals.add(local.id);
					count++;
				}
			}
		}
		this.localsInTable = count > MOST_LOCALS;
		if (this.localsInTable) {
			this.out.append("  local __l = {}\n");
		}
		writeBlock(function.body, 1);
		if (!this.handleLocals.isEmpty()) {
			this.out.append("  ").append(keepLocals()).append('\n');
		}
		this.out.append("end\n");
	}

	/** At a return, the handles the locals still point at keep their ids for good, as in 1.29. */
	private String keepLocals() {
		final StringBuilder code = new StringBuilder();
		for (int i = 0; i < this.handleLocals.size(); i++) {
			code.append(i == 0 ? "__hkeep(" : (i % MOST_ARGUMENTS) == 0 ? ") __hkeep(" : ", ")
					.append(variable(this.handleLocals.get(i)));
		}
		return code.append(')').toString();
	}

	/** Where a variable is: a global, a local of its own or one in the table of the locals. */
	private String variable(final String id) {
		return isInTable(id) ? "__l." + lua(id) : lua(id);
	}

	private boolean isInTable(final String id) {
		return this.localsInTable && this.localTypes.containsKey(id) && !this.parameterNames.contains(id);
	}

	/** Whether the local counts the handle it points at. */
	private String countingFlag(final String id) {
		return (isInTable(id) ? "__l." : "") + "__c_" + lua(id);
	}

	private void indent(final int level) {
		for (int i = 0; i < level; i++) {
			this.out.append("  ");
		}
	}

	private void writeBlock(final List<Statement> block, final int level) {
		for (final Statement statement : block) {
			writeStatement(statement, level);
		}
	}

	private void writeStatement(final Statement statement, final int level) {
		indent(level);
		if (statement instanceof Local) {
			final Local local = (Local) statement;
			this.localTypes.put(local.id, local.type);
			this.localArrays.put(local.id, local.array);
			final String value = (local.init == null) || local.array ? startingValue(local.type, local.array)
					: coerce(expression(local.init), local.type);
			this.unset.remove(local.id);
			if (this.mapInJass && (local.init == null) && !local.array) {
				this.unset.add(local.id);
			}
			final String declared = this.localsInTable ? "" : "local ";
			this.out.append(declared).append(variable(local.id)).append(" = ").append(value);
			if (!local.array && isHandleType(local.type)) {
				// the starting value points at no handle yet; the first set counts the new one only
				this.out.append(' ').append(declared).append(countingFlag(local.id)).append(" = false");
			}
			this.out.append('\n');
		}
		else if (statement instanceof Set_) {
			final Set_ set = (Set_) statement;
			final String type = typeOfVariable(set.id);
			final String name = variable(set.id);
			final boolean local = this.localTypes.containsKey(set.id);
			if (isHandleType(type) && !this.parameterNames.contains(set.id)) {
				// A handle variable points at the handle it holds, which a destroyed handle's id waits for.
				final String value = coerce(expression(set.value), type);
				if (set.index != null) {
					this.out.append("do local __i, __n = ").append(expression(set.index).code).append(", ").append(value)
							.append(" __href(").append(name).append("[__i], __n) ").append(name).append("[__i] = __n end\n");
				}
				else if (local) {
					this.out.append("do local __n = ").append(value).append(" __href(")
							.append(countingFlag(set.id)).append(" and ").append(name).append(" or nil, __n) ")
							.append(countingFlag(set.id)).append(" = true ")
							.append(name).append(" = __n end\n");
				}
				else {
					this.out.append("do local __n = ").append(value).append(" __href(").append(name).append(", __n) ")
							.append(name).append(" = __n end\n");
				}
				if (set.index == null) {
					this.unset.remove(set.id);
				}
				return;
			}
			if (!local && (set.index == null) && isWatched(set.id, type)) {
				this.out.append("do local __o, __n = ").append(name).append(", ")
						.append(coerce(expression(set.value), type)).append(' ').append(name).append(" = __n __changed(\"")
						.append(set.id).append("\", ").append("__o == __u and 0 or __o, __n) end\n");
				this.unset.remove(set.id);
				return;
			}
			this.out.append(name);
			if (set.index != null) {
				this.out.append('[').append(expression(set.index).code).append(']');
			}
			this.out.append(" = ").append(coerce(expression(set.value), type)).append('\n');
			if (set.index == null) {
				this.unset.remove(set.id);
			}
		}
		else if (statement instanceof CallStatement) {
			this.out.append(call(((CallStatement) statement).call).code).append('\n');
		}
		else if (statement instanceof If) {
			final If conditional = (If) statement;
			final Set<String> after = new HashSet<>();
			for (int i = 0; i < conditional.conditions.size(); i++) {
				if (i > 0) {
					indent(level);
				}
				this.out.append(i == 0 ? "if " : "elseif ").append(expression(conditional.conditions.get(i)).code)
						.append(" then\n");
				final Set<String> before = this.unset;
				this.unset = new HashSet<>(before);
				writeBlock(conditional.branches.get(i), level + 1);
				after.addAll(this.unset);
				this.unset = before;
			}
			if (conditional.otherwise != null) {
				indent(level);
				this.out.append("else\n");
				writeBlock(conditional.otherwise, level + 1);
			}
			this.unset.addAll(after);
			indent(level);
			this.out.append("end\n");
		}
		else if (statement instanceof Loop) {
			this.out.append("while true do\n");
			// What is set where the loop starts is set in every round.
			this.loopExits.push(new HashSet<>());
			writeBlock(((Loop) statement).body, level + 1);
			this.unset = this.loopExits.pop();
			indent(level);
			this.out.append("end\n");
		}
		else if (statement instanceof ExitWhen) {
			this.out.append("if ").append(expression(((ExitWhen) statement).condition).code).append(" then break end\n");
			if (!this.loopExits.isEmpty()) {
				this.loopExits.peek().addAll(this.unset);
			}
		}
		else if (statement instanceof Return) {
			final Return result = (Return) statement;
			final String keep = this.handleLocals.isEmpty() ? "" : keepLocals() + " ";
			if (result.value == null) {
				this.out.append("do ").append(keep).append("return end\n");
			}
			else if (keep.isEmpty()) {
				this.out.append("do return ").append(coerce(expression(result.value), this.current.returnType))
						.append(" end\n");
			}
			else {
				this.out.append("do local __r = ").append(coerce(expression(result.value), this.current.returnType))
						.append(' ').append(keep).append("return __r end\n");
			}
			this.unset = new HashSet<>();
		}
	}

	private String typeOfVariable(final String id) {
		final String local = this.localTypes.get(id);
		if (local != null) {
			return local;
		}
		final String global = this.globalTypes.get(id);
		if (global == null) {
			throw new TranspileException("the variable " + id + " is not declared");
		}
		return global;
	}

	/** An integer where a real is expected becomes a real. */
	private static String coerce(final Typed value, final String target) {
		if ("real".equals(target) && "integer".equals(value.type)) {
			return asReal(value);
		}
		return nullAs(value, target).code;
	}

	/** An integer as the real the original game makes of it (cut, not rounded), written out for literals. */
	private static String asReal(final Typed value) {
		if (value.code.matches("-?[0-9]+")) {
			return realLiteral(JassNumbers.fromInt((int) Long.parseLong(value.code)));
		}
		return "__i2r(" + value.code + ")";
	}

	private static String realLiteral(final double value) {
		if ((value == Math.rint(value)) && (Math.abs(value) < 1e15)) {
			return (value == 0 ? "0" : Long.toString((long) value)) + ".0";
		}
		return Double.toHexString(value);
	}

	private Typed call(final Call call) {
		final Function signature = this.signatures.get(call.id);
		if (signature == null) {
			throw new TranspileException("the function " + call.id + " is not declared");
		}
		final StringBuilder code = new StringBuilder(lua(call.id)).append('(');
		for (int i = 0; i < call.arguments.size(); i++) {
			if (i > 0) {
				code.append(", ");
			}
			final String parameterType = i < signature.parameterTypes.size() ? signature.parameterTypes.get(i) : "";
			code.append(coerce(expression(call.arguments.get(i)), parameterType));
		}
		code.append(')');
		return new Typed(code.toString(), signature.returnType);
	}

	private static boolean isNumber(final String type) {
		return "integer".equals(type) || "real".equals(type);
	}

	private Typed expression(final Expression expression) {
		if (expression instanceof Literal) {
			final Literal literal = (Literal) expression;
			switch (literal.kind) {
			case INT:
				return new Typed(integerLiteral(literal.text), "integer");
			case REAL: {
				String text = literal.text;
				if (text.startsWith(".")) {
					text = "0" + text;
				}
				if (text.endsWith(".")) {
					text = text + "0";
				}
				final String parsed = realLiteral(JassNumbers.parseLiteral(text));
				return new Typed(parsed.startsWith("-") ? "(" + parsed + ")" : parsed, "real");
			}
			case STRING:
				return new Typed(quote(literal.text), "string", true);
			default:
				return new Typed(Long.toString(rawcode(literal.text)), "integer");
			}
		}
		if (expression instanceof Word) {
			final String word = ((Word) expression).text;
			return new Typed("null".equals(word) ? "nil" : word, "null".equals(word) ? "null" : "boolean");
		}
		if (expression instanceof Name) {
			final String id = ((Name) expression).id;
			final String type = typeOfVariable(id);
			if (this.unset.contains(id)) {
				return new Typed("(" + variable(id) + " == " + UNSET + " and __stop(\"" + id + "\") or " + variable(id) + ")",
						type);
			}
			return new Typed(variable(id), type);
		}
		if (expression instanceof Index) {
			final Index index = (Index) expression;
			return new Typed(variable(index.id) + "[" + expression(index.index).code + "]", typeOfVariable(index.id));
		}
		if (expression instanceof Call) {
			return call((Call) expression);
		}
		if (expression instanceof FunctionRef) {
			return new Typed(lua(((FunctionRef) expression).id), "code");
		}
		if (expression instanceof Unary) {
			final Unary unary = (Unary) expression;
			final Typed operand = expression(unary.operand);
			if (unary.op.equals("not")) {
				return new Typed("(not " + operand.code + ")", "boolean");
			}
			if ("real".equals(operand.type)) {
				// there is no negative zero
				return new Typed("(0.0 - " + operand.code + ")", operand.type);
			}
			if (operand.code.matches("[0-9]+")) {
				return new Typed("(-" + operand.code + ")", operand.type);
			}
			return new Typed("__i32(-" + operand.code + ")", operand.type);
		}
		final Binary binary = (Binary) expression;
		Typed left = expression(binary.left);
		Typed right = expression(binary.right);
		left = nullAs(left, right.type);
		right = nullAs(right, left.type);
		switch (binary.op) {
		case "and":
		case "or":
			return new Typed("(" + left.code + " " + binary.op + " " + right.code + ")", "boolean");
		case "==":
			// Reals are equal within a small tolerance; they are not unequal by it (the original game's rule).
			if (isNumber(left.type) && isNumber(right.type) && ("real".equals(left.type) || "real".equals(right.type))) {
				return new Typed("__req(" + coerce(left, "real") + ", " + coerce(right, "real") + ")", "boolean");
			}
			if (this.enumTypes.contains(left.type) || this.enumTypes.contains(right.type)) {
				return new Typed("__heq(" + left.code + ", " + right.code + ")", "boolean");
			}
			return new Typed("(" + left.code + " == " + right.code + ")", "boolean");
		case "!=":
			if (this.enumTypes.contains(left.type) || this.enumTypes.contains(right.type)) {
				return new Typed("(not __heq(" + left.code + ", " + right.code + "))", "boolean");
			}
			return new Typed("(" + left.code + " ~= " + right.code + ")", "boolean");
		case "<":
		case ">":
		case "<=":
		case ">=":
			return new Typed("(" + left.code + " " + binary.op + " " + right.code + ")", "boolean");
		case "+":
			if ("string".equals(left.type) || "string".equals(right.type)) {
				if (this.mapInJass && !left.isSet && !right.isSet) {
					return new Typed("__cat(" + left.code + ", " + right.code + ")", "string");
				}
				return new Typed("(" + nonNull(left) + " .. " + nonNull(right) + ")", "string", true);
			}
			return arithmetic("__ra", "+", left, right);
		case "-":
			return arithmetic("__rs", "-", left, right);
		case "*":
			return arithmetic("__rm", "*", left, right);
		case "/":
			if ("integer".equals(left.type) && "integer".equals(right.type)) {
				return new Typed("__idiv(" + left.code + ", " + right.code + ")", "integer");
			}
			return new Typed("__rd(" + coerce(left, "real") + ", " + coerce(right, "real") + ")", "real");
		default:
			throw new TranspileException("unknown operator " + binary.op);
		}
	}

	/** Integers wrap at 32 bits; reals are the original game's software floats, which Lua's own numbers are not. */
	private static Typed arithmetic(final String realFunction, final String operator, final Typed left,
			final Typed right) {
		if ("integer".equals(left.type) && "integer".equals(right.type)) {
			return new Typed("__i32(" + left.code + " " + operator + " " + right.code + ")", "integer");
		}
		if (isNumber(left.type) && isNumber(right.type)) {
			return new Typed(realFunction + "(" + coerce(left, "real") + ", " + coerce(right, "real") + ")", "real");
		}
		return new Typed("(" + left.code + " " + operator + " " + right.code + ")", left.type);
	}

	/** Beside a number or a boolean null is the zero of its type. */
	private static Typed nullAs(final Typed value, final String otherType) {
		if ("null".equals(value.type) && (isNumber(otherType) || "boolean".equals(otherType))) {
			return new Typed(defaultValue(otherType, false), otherType);
		}
		return value;
	}

	/** A null string joins as an empty one. */
	private static String nonNull(final Typed value) {
		return value.isSet ? value.code : "(" + value.code + " or \"\")";
	}

	private static String resultType(final Typed left, final Typed right) {
		if (isNumber(left.type) && isNumber(right.type)) {
			return "integer".equals(left.type) && "integer".equals(right.type) ? "integer" : "real";
		}
		return left.type;
	}

	private static String integerLiteral(final String text) {
		if (text.startsWith("0x") || text.startsWith("0X")) {
			// JASS integers have 32 bits: 0xFFFFFFFF is -1.
			return integerCode((int) Long.parseLong(text.substring(2), 16));
		}
		if ((text.length() > 1) && text.startsWith("0")) {
			return integerCode((int) Long.parseLong(text, 8));
		}
		// decimal literals wrap at 32 bits too: 4294967297 is 1
		return integerCode(new java.math.BigInteger(text).intValue());
	}

	/** Lua reads 2147483648 as a real, so the smallest integer is written as a sum. */
	private static String integerCode(final int value) {
		return value == Integer.MIN_VALUE ? "(-2147483647 - 1)" : Integer.toString(value);
	}

	private static long rawcode(final String text) {
		if (text.startsWith("\\") && (text.length() == 2)) {
			return escaped(text.charAt(1));
		}
		int value = 0;
		for (final byte part : JassStrings.toBytes(text)) {
			value = (value << 8) | (part & 0xFF);
		}
		return value;
	}

	private static String quote(final String text) {
		final StringBuilder quoted = new StringBuilder("\"");
		for (int i = 0; i < text.length(); i++) {
			final char c = text.charAt(i);
			switch (c) {
			case '"':
				quoted.append("\\\"");
				break;
			case '\\':
				quoted.append("\\\\");
				break;
			case '\n':
				quoted.append("\\n");
				break;
			case '\r':
				quoted.append("\\r");
				break;
			case '\t':
				quoted.append("\\t");
				break;
			default:
				quoted.append(c);
			}
		}
		return quoted.append('"').toString();
	}
}
