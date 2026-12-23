/*
 * Lex file for SmashJass
 */
package net.warsmash.parsers.jass;

%%
 
%byaccj /* using byaccj mode even though bison will be used to compile */

%line
%column

%class SmashJassLexer

%{

	private Object yylval;
	public Object getLVal() {
		return yylval;
	}
	
	public int getLine() {
		return yyline;
	}
	
	public int getColumn() {
		return yycolumn;
	}

	/* The names read so far, each once: a script uses the same few thousand names again and again. */
	private String[] names = new String[1024];
	private int nameCount;

	/* The current match ends no line, so the scanner need not look through it for the next one's line and column. */
	private boolean plainMatch;

	/* The text of the current match, the same string for the same name. */
	private String name() {
		plainMatch = true;
		final int length = zzMarkedPos - zzStartRead;
		int hash = 0; /* that of the string */
		for (int i = zzStartRead; i < zzMarkedPos; i++) {
			hash = (hash * 31) + zzBuffer[i];
		}
		int slot = nameSlot(hash);
		for (; names[slot] != null; slot = (slot + 1) & (names.length - 1)) {
			final String known = names[slot];
			if ((known.hashCode() == hash) && (known.length() == length) && matches(known)) {
				return known;
			}
		}
		final String name = yytext();
		names[slot] = name;
		if ((++nameCount * 2) > names.length) {
			final String[] all = names;
			names = new String[all.length * 2];
			for (final String moved : all) {
				if (moved != null) {
					slot = nameSlot(moved.hashCode());
					while (names[slot] != null) {
						slot = (slot + 1) & (names.length - 1);
					}
					names[slot] = moved;
				}
			}
		}
		return name;
	}

	private int nameSlot(final int hash) {
		final int spread = hash * 0x9E3779B9;
		return (spread ^ (spread >>> 16)) & (names.length - 1);
	}

	private boolean matches(final String text) {
		for (int i = 0; i < text.length(); i++) {
			if (text.charAt(i) != zzBuffer[zzStartRead + i]) {
				return false;
			}
		}
		return true;
	}

	/* The next input character after the current match, or -1 at the end of the input. */
	private int peekNext() throws java.io.IOException {
		if ((zzMarkedPos >= zzEndRead) && (zzAtEOF || zzRefill())) {
			return -1;
		}
		return zzBuffer[zzMarkedPos];
	}

	/* Adds the following characters that are digits of the given radix to the current match. */
	private void extendDigits(final int radix) throws java.io.IOException {
		int c;
		while (((c = peekNext()) != -1) && (Character.digit((char) c, radix) != -1)) {
			zzMarkedPos++;
		}
	}

	/* Literals keep their low 32 bits, as in the original game, which also refuses a prefix without digits ("0x"). */
	private int parseLiteral(final int prefixLength, final int radix) {
		if (yylength() == prefixLength) {
			throw new IllegalStateException((getLine() + 1) + ":" + getColumn() + ": Missing digits in '" + yytext() + "'");
		}
		int value = 0;
		for (int i = prefixLength; i < yylength(); i++) {
			final int digit = Character.digit(yycharat(i), radix);
			if (digit == -1) {
				throw new IllegalStateException((getLine() + 1) + ":" + getColumn() + ": Invalid digit in '" + yytext() + "'");
			}
			value = (value * radix) + digit;
		}
		return value;
	}

	/*
	 * Warcraft III reads the escapes \n \t \r \b \f \" \' and \\ in one pass from left to right, so "a\\nb" is a
	 * backslash, n and b, and a path like "Maps\\new.txt" keeps its backslash. Any other escape (\q, \0, \x41, a backslash and a
	 * digit) is a syntax error there that refuses the whole script.
	 */
	private String unescapeStringLiteral(final String content) {
		if (content.indexOf('\\') == -1) {
			return content;
		}
		final StringBuilder result = new StringBuilder(content.length());
		for (int i = 0; i < content.length(); i++) {
			final char c = content.charAt(i);
			if ((c != '\\') || (i + 1 == content.length())) {
				result.append(c);
				continue;
			}
			final char escaped = content.charAt(++i);
			switch (escaped) {
			case 'n':
				result.append('\n');
				break;
			case 't':
				result.append('\t');
				break;
			case 'r':
				result.append('\r');
				break;
			case 'b':
				result.append('\b');
				break;
			case 'f':
				result.append('\f');
				break;
			case '"':
			case '\'':
			case '\\':
				result.append(escaped);
				break;
			default:
				throw new IllegalStateException((getLine() + 1) + ":" + getColumn() + ": Invalid string escape "
						+ c + escaped);
			}
		}
		return result.toString();
	}

	/*
	 * A rawcode is its bytes as base 256 digits, so 'C' is 67, not 'C\0\0\0'. The original game takes one byte, four
	 * bytes without a backslash, or one escape alone ('\n' is 10); 'ab', 'a\\bc', '\n\n\n\n' and '\q' are syntax
	 * errors there.
	 */
	private int rawcodeValue() throws java.io.IOException {
		String text = yytext();
		if (text.equals("'\\'") && (peekNext() == '\'')) {
			// The expression stops at the quote of '\''.
			zzMarkedPos++;
			text = yytext();
		}
		final String content = text.substring(1, text.length() - 1);
		if (content.indexOf('\\') != -1) {
			final int escaped = content.length() == 2 ? rawcodeEscape(content.charAt(1)) : -1;
			if ((content.charAt(0) != '\\') || (escaped == -1)) {
				throw new IllegalStateException((getLine() + 1) + ":" + getColumn() + ": Invalid rawcode " + text);
			}
			return escaped;
		}
		final byte[] rawcodeBytes = content.getBytes(java.nio.charset.StandardCharsets.UTF_8);
		if ((rawcodeBytes.length != 1) && (rawcodeBytes.length != 4)) {
			throw new IllegalStateException((getLine() + 1) + ":" + getColumn() + ": Invalid rawcode " + text);
		}
		int rawcode = 0;
		for (int i = 0; i < rawcodeBytes.length; i++) {
			rawcode = (rawcode << 8) | (rawcodeBytes[i] & 0xFF);
		}
		return rawcode;
	}

	private static int rawcodeEscape(final char c) {
		switch (c) {
		case 'n':
			return '\n';
		case 't':
			return '\t';
		case 'r':
			return '\r';
		case 'b':
			return '\b';
		case 'f':
			return '\f';
		case '"':
		case '\'':
		case '\\':
			return c;
		default:
			return -1;
		}
	}

	/*
	 * The regular expressions only match a lone "0" before other digits, so the original game's octal ("010" is 8),
	 * upper case hex ("0X1F") and leading zero real ("01.5") forms are read here. "08" is a syntax error there.
	 */
	private int zeroPrefixedLiteral() throws java.io.IOException {
		if (peekNext() == 'X') {
			zzMarkedPos++;
			extendDigits(16);
			yylval = parseLiteral(2, 16);
			return SmashJassParser.Lexer.HEX_CONSTANT;
		}
		extendDigits(10);
		if (peekNext() == '.') {
			zzMarkedPos++;
			extendDigits(10);
			yylval = com.etheller.interpreter.ast.util.JassNumbers.parseLiteral(yytext());
			return SmashJassParser.Lexer.REAL;
		}
		yylval = parseLiteral(0, 8);
		return SmashJassParser.Lexer.INTEGER;
	}

%}


EQUALS = "="

PLUSEQUALS = "+="

MINUSEQUALS = "-="

PLUSPLUS = "++"

MINUSMINUS = "--"


GLOBALS = "globals"
ENDGLOBALS = "endglobals"

NATIVE = "native" 

FUNCTION = "function"
TAKES = "takes"
RETURNS = "returns"
ENDFUNCTION = "endfunction"
NOTHING = "nothing"

STRUCT = "struct"
ENDSTRUCT = "endstruct"

LIBRARY = "library"
LIBRARY_ONCE = "library_once"
ENDLIBRARY = "endlibrary"

SCOPE = "scope"
ENDSCOPE = "endscope"

INTERFACE = "interface"
ENDINTERFACE = "endinterface"
REQUIRES = "requires"
USES = "uses"
NEEDS = "needs"
OPTIONAL = "optional"
INITIALIZER = "initializer"
DEFAULTS = "defaults"

PRIVATE = "private"
PUBLIC = "public"
READONLY = "readonly"

OPERATOR = "operator"

IMPLEMENT = "implement"

MODULE = "module"
ENDMODULE = "endmodule"

METHOD = "method"
ENDMETHOD = "endmethod"
STATIC = "static"

CALL = "call"
SET = "set"
RETURN = "return"

ARRAY = "array"

TYPE = "type"

EXTENDS = "extends"

IF = "if"
THEN = "then"
ELSE = "else"
ENDIF = "endif"
ELSEIF = "elseif"
CONSTANT = "constant"
LOCAL = "local"
LOOP = "loop"
ENDLOOP = "endloop"
EXITWHEN = "exitwhen"
DEBUG = "debug"

STRING_LITERAL = "\""(("\\"[^])|[^"\"""\\"])*?"\""

 
INTEGER = [0]|([1-9][0-9]*)
 
HEX_CONSTANT = "0x"(([0-9]|[a-f]|[A-F])*)
DOLLAR_HEX_CONSTANT = "$"(([0-9]|[A-F])*)

RAWCODE = ("\'"[^"\'"]*?"\'")

REAL = (([0]|([1-9][0-9]*))"."[0-9]*)|("."([0-9]+))

NULL = "null"
TRUE = "true"
FALSE = "false"

NOT = "not"
OR = "or"
AND = "and"

ID = ([a-zA-Z_][a-zA-Z_0-9]*)

/* The game takes a UTF-8 byte order mark outside strings and comments as a space: some map tools save the script
   with one in front. */
WS = [ \t\uFEFF]+

NEWLINE = "//".*?"\r\n" | "//".*?"\n" | "//".*?"\r" | "\r" "\n" | "\n" | "\r" | "//".*?

TIMES="*"
DIVIDE="/"
PLUS="+"
MINUS="-"
LESS="<"
GREATER=">"
LESS_EQUALS="<="
GREATER_EQUALS=">="
DOUBLE_EQUALS="=="
NOT_EQUALS="!="
OPEN_BRACKET="["
CLOSE_BRACKET="]"
OPEN_PARENS="("
CLOSE_PARENS=")"

COMMA=","

DOT="."

MULTILINE_COMMENT = ("/*"(("*"[^"/"])|[^"*"])*?"*/")

%%

{EQUALS} { return SmashJassParser.Lexer.EQUALS; }
{PLUSEQUALS} { return SmashJassParser.Lexer.PLUSEQUALS; }
{MINUSEQUALS} { return SmashJassParser.Lexer.MINUSEQUALS; }
{PLUSPLUS} { return SmashJassParser.Lexer.PLUSPLUS; }
{MINUSMINUS} { return SmashJassParser.Lexer.MINUSMINUS; }
{GLOBALS} { return SmashJassParser.Lexer.GLOBALS; }
{ENDGLOBALS} { return SmashJassParser.Lexer.ENDGLOBALS; }
{NATIVE} { return SmashJassParser.Lexer.NATIVE; }
{FUNCTION} { return SmashJassParser.Lexer.FUNCTION; }
{TAKES} { return SmashJassParser.Lexer.TAKES; }
{RETURNS} { return SmashJassParser.Lexer.RETURNS; }
{ENDFUNCTION} { return SmashJassParser.Lexer.ENDFUNCTION; }
{NOTHING} { return SmashJassParser.Lexer.NOTHING; }
{STRUCT} { return SmashJassParser.Lexer.STRUCT; }
{ENDSTRUCT} { return SmashJassParser.Lexer.ENDSTRUCT; }
{LIBRARY} { return SmashJassParser.Lexer.LIBRARY; }
{LIBRARY_ONCE} { return SmashJassParser.Lexer.LIBRARY_ONCE; }
{ENDLIBRARY} { return SmashJassParser.Lexer.ENDLIBRARY; }
{SCOPE} { return SmashJassParser.Lexer.SCOPE; }
{ENDSCOPE} { return SmashJassParser.Lexer.ENDSCOPE; }
{INTERFACE} { return SmashJassParser.Lexer.INTERFACE; }
{ENDINTERFACE} { return SmashJassParser.Lexer.ENDINTERFACE; }
{REQUIRES} { return SmashJassParser.Lexer.REQUIRES; }
{USES} { return SmashJassParser.Lexer.REQUIRES; }
{NEEDS} { return SmashJassParser.Lexer.REQUIRES; }
{OPTIONAL} { return SmashJassParser.Lexer.OPTIONAL; }
{INITIALIZER} { return SmashJassParser.Lexer.INITIALIZER; }
{DEFAULTS} { return SmashJassParser.Lexer.DEFAULTS; }
{PRIVATE} { return SmashJassParser.Lexer.PRIVATE; }
{PUBLIC} { return SmashJassParser.Lexer.PUBLIC; }
{READONLY} { return SmashJassParser.Lexer.READONLY; }
{OPERATOR} { return SmashJassParser.Lexer.OPERATOR; }
{IMPLEMENT} { return SmashJassParser.Lexer.IMPLEMENT; }
{MODULE} { return SmashJassParser.Lexer.MODULE; }
{ENDMODULE} { return SmashJassParser.Lexer.ENDMODULE; }
{METHOD} { return SmashJassParser.Lexer.METHOD; }
{ENDMETHOD} { return SmashJassParser.Lexer.ENDMETHOD; }
{STATIC} { return SmashJassParser.Lexer.STATIC; }
{CALL} { return SmashJassParser.Lexer.CALL; }
{SET} { return SmashJassParser.Lexer.SET; }
{RETURN} { return SmashJassParser.Lexer.RETURN; }
{ARRAY} { return SmashJassParser.Lexer.ARRAY; }
{TYPE} { return SmashJassParser.Lexer.TYPE; }
{EXTENDS} { return SmashJassParser.Lexer.EXTENDS; }
{IF} { return SmashJassParser.Lexer.IF; }
{THEN} { return SmashJassParser.Lexer.THEN; }
{ELSE} { return SmashJassParser.Lexer.ELSE; }
{ENDIF} { return SmashJassParser.Lexer.ENDIF; }
{ELSEIF} { return SmashJassParser.Lexer.ELSEIF; }
{CONSTANT} { return SmashJassParser.Lexer.CONSTANT; }
{LOCAL} { return SmashJassParser.Lexer.LOCAL; }
{LOOP} { return SmashJassParser.Lexer.LOOP; }
{ENDLOOP} { return SmashJassParser.Lexer.ENDLOOP; }
{EXITWHEN} { return SmashJassParser.Lexer.EXITWHEN; }
{DEBUG} { return SmashJassParser.Lexer.DEBUG; }
{STRING_LITERAL} {
	yylval = unescapeStringLiteral(new String(zzBuffer, zzStartRead + 1, yylength() - 2));
	return SmashJassParser.Lexer.STRING_LITERAL; }
{INTEGER} {
	if ((yylength() == 1) && (yycharat(0) == '0')) {
		return zeroPrefixedLiteral();
	}
	yylval = parseLiteral(0, 10);
	return SmashJassParser.Lexer.INTEGER; }
{HEX_CONSTANT} {
	yylval = parseLiteral(2, 16);
	return SmashJassParser.Lexer.HEX_CONSTANT; }
{DOLLAR_HEX_CONSTANT} {
	/* lower case digits are valid too ("$1f") */
	extendDigits(16);
	yylval = parseLiteral(1, 16);
	return SmashJassParser.Lexer.DOLLAR_HEX_CONSTANT; }
{RAWCODE} {
	yylval = rawcodeValue();
	return SmashJassParser.Lexer.RAWCODE; }
{REAL} {
	yylval = com.etheller.interpreter.ast.util.JassNumbers.parseLiteral(yytext());
	return SmashJassParser.Lexer.REAL; }
{NULL} { return SmashJassParser.Lexer.NULL; }
{TRUE} { return SmashJassParser.Lexer.TRUE; }
{FALSE} { return SmashJassParser.Lexer.FALSE; }
{NOT} { return SmashJassParser.Lexer.NOT; }
{OR} { return SmashJassParser.Lexer.OR; }
{AND} { return SmashJassParser.Lexer.AND; }
{ID} {
	yylval = name();
	return SmashJassParser.Lexer.ID; }
{WS} { plainMatch = zzBuffer[zzStartRead] != '/'; /* skip this, a comment may have lines */ }
{NEWLINE} { return SmashJassParser.Lexer.NEWLINE; }
{MULTILINE_COMMENT} { plainMatch = zzBuffer[zzStartRead] != '/'; /* skip this, a comment may have lines */ }
{TIMES} { return SmashJassParser.Lexer.TIMES; }
{DIVIDE} { return SmashJassParser.Lexer.DIVIDE; }
{PLUS} { return SmashJassParser.Lexer.PLUS; }
{MINUS} { return SmashJassParser.Lexer.MINUS; }
{LESS} { return SmashJassParser.Lexer.LESS; }
{GREATER} { return SmashJassParser.Lexer.GREATER; }
{LESS_EQUALS} { return SmashJassParser.Lexer.LESS_EQUALS; }
{GREATER_EQUALS} { return SmashJassParser.Lexer.GREATER_EQUALS; }
{DOUBLE_EQUALS} { return SmashJassParser.Lexer.DOUBLE_EQUALS; }
{NOT_EQUALS} { return SmashJassParser.Lexer.NOT_EQUALS; }
{OPEN_BRACKET} { return SmashJassParser.Lexer.OPEN_BRACKET; }
{CLOSE_BRACKET} { return SmashJassParser.Lexer.CLOSE_BRACKET; }
{OPEN_PARENS} { return SmashJassParser.Lexer.OPEN_PAREN; }
{CLOSE_PARENS} { return SmashJassParser.Lexer.CLOSE_PAREN; }

{COMMA} { return SmashJassParser.Lexer.COMMA; }
{DOT} { return SmashJassParser.Lexer.DOT; }

/* detect errors, print unknown chars */
[^] { throw new IllegalStateException((getLine()+1) + ":" + getColumn() +": Unexpected character '" + yytext() + "'"); }
