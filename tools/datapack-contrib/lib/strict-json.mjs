// Strict JSON parser for human-edited datapack sources.
// Native JSON.parse silently keeps only the last duplicate object key; contribution
// review must fail closed instead. This parser implements the JSON grammar directly,
// rejects duplicate keys, trailing garbage, malformed strings/numbers, and reports
// 1-based line/column positions. Objects use null prototypes so a literal "__proto__"
// key cannot mutate object prototypes while it is being rejected by the schema.

export class StrictJsonError extends Error {
  constructor(message, text, index, label = "JSON") {
    const pos = lineAndColumn(text, index);
    super(label + ":" + pos.line + ":" + pos.column + ": " + message);
    this.name = "StrictJsonError";
    this.line = pos.line;
    this.column = pos.column;
    this.index = index;
    this.label = label;
  }
}

function lineAndColumn(text, index) {
  let line = 1;
  let column = 1;
  const end = Math.min(index, text.length);
  for (let i = 0; i < end; i += 1) {
    if (text.charCodeAt(i) === 10) {
      line += 1;
      column = 1;
    } else {
      column += 1;
    }
  }
  return { line, column };
}

const NUMBER_PATTERN = /^-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?/;
const HEX_PATTERN = /^[0-9A-Fa-f]{4}$/;

class Parser {
  constructor(text, label) {
    this.text = text;
    this.label = label;
    this.index = 0;
  }

  error(message, index = this.index) {
    throw new StrictJsonError(message, this.text, index, this.label);
  }

  current() {
    return this.index < this.text.length ? this.text[this.index] : "";
  }

  skipWhitespace() {
    while (this.index < this.text.length) {
      const ch = this.text[this.index];
      if (ch !== " " && ch !== "\t" && ch !== "\n" && ch !== "\r") break;
      this.index += 1;
    }
  }

  expect(ch) {
    if (this.current() !== ch) this.error("expected '" + ch + "'");
    this.index += 1;
  }

  parse() {
    this.skipWhitespace();
    const value = this.parseValue(0);
    this.skipWhitespace();
    if (this.index !== this.text.length) this.error("trailing characters after the root JSON value");
    return value;
  }

  parseValue(depth) {
    if (depth > 64) this.error("JSON nesting exceeds the 64-level safety limit");
    this.skipWhitespace();
    const ch = this.current();
    if (ch === "{") return this.parseObject(depth);
    if (ch === "[") return this.parseArray(depth);
    if (ch === "\"") return this.parseString();
    if (ch === "t") return this.parseLiteral("true", true);
    if (ch === "f") return this.parseLiteral("false", false);
    if (ch === "n") return this.parseLiteral("null", null);
    if (ch === "-" || (ch >= "0" && ch <= "9")) return this.parseNumber();
    this.error(ch ? "unexpected character " + JSON.stringify(ch) : "unexpected end of input");
  }

  parseLiteral(literal, value) {
    if (!this.text.startsWith(literal, this.index)) this.error("invalid literal");
    this.index += literal.length;
    return value;
  }

  parseNumber() {
    const start = this.index;
    const match = NUMBER_PATTERN.exec(this.text.slice(start));
    if (!match) this.error("invalid number", start);
    this.index += match[0].length;
    // A digit immediately after the token means the number grammar was incomplete
    // (the leading-zero and fraction/exponent forms are already covered above).
    if (/[0-9A-Za-z_.+-]/.test(this.current())) this.error("invalid character in number");
    const value = Number(match[0]);
    if (!Number.isFinite(value)) this.error("number is not representable as a finite IEEE-754 double", start);
    return value;
  }

  parseString() {
    const start = this.index;
    this.expect("\"");
    while (this.index < this.text.length) {
      const code = this.text.charCodeAt(this.index);
      if (code === 0x22) {
        this.index += 1;
        const raw = this.text.slice(start, this.index);
        try {
          return JSON.parse(raw);
        } catch (error) {
          this.error("invalid string escape: " + error.message, start);
        }
      }
      if (code < 0x20) this.error("unescaped control character in string");
      if (code === 0x5c) {
        const escapeIndex = this.index;
        this.index += 1;
        const esc = this.current();
        if ("\"\\/bfnrt".includes(esc)) {
          this.index += 1;
          continue;
        }
        if (esc === "u") {
          const hex = this.text.slice(this.index + 1, this.index + 5);
          if (!HEX_PATTERN.test(hex)) this.error("invalid Unicode escape in string", escapeIndex);
          this.index += 5;
          continue;
        }
        this.error("invalid escape in string", escapeIndex);
      }
      this.index += 1;
    }
    this.error("unterminated string", start);
  }

  parseArray(depth) {
    this.expect("[");
    const out = [];
    this.skipWhitespace();
    if (this.current() === "]") {
      this.index += 1;
      return out;
    }
    for (;;) {
      out.push(this.parseValue(depth + 1));
      this.skipWhitespace();
      const ch = this.current();
      if (ch === ",") {
        this.index += 1;
        this.skipWhitespace();
        if (this.current() === "]") this.error("trailing comma in array");
        continue;
      }
      if (ch === "]") {
        this.index += 1;
        return out;
      }
      this.error("expected ',' or ']' in array");
    }
  }

  parseObject(depth) {
    this.expect("{");
    const out = Object.create(null);
    this.skipWhitespace();
    if (this.current() === "}") {
      this.index += 1;
      return out;
    }
    for (;;) {
      this.skipWhitespace();
      if (this.current() !== "\"") this.error("object keys must be JSON strings");
      const keyIndex = this.index;
      const key = this.parseString();
      if (Object.prototype.hasOwnProperty.call(out, key)) {
        this.error("duplicate object key " + JSON.stringify(key), keyIndex);
      }
      this.skipWhitespace();
      this.expect(":");
      out[key] = this.parseValue(depth + 1);
      this.skipWhitespace();
      const ch = this.current();
      if (ch === ",") {
        this.index += 1;
        this.skipWhitespace();
        if (this.current() === "}") this.error("trailing comma in object");
        continue;
      }
      if (ch === "}") {
        this.index += 1;
        return out;
      }
      this.error("expected ',' or '}' in object");
    }
  }
}

export function parseJsonStrict(text, label = "JSON") {
  return new Parser(text, label).parse();
}
