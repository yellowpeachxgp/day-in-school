// Zero-dependency Kotlin lexical & structural helpers for tools/ui-token-check.

/**
 * Kotlin lexical sanitizer that preserves exact UTF-16 indices and newlines.
 * - Line comments (//...) and nested block comments become spaces.
 * - String/raw-string/char contents become spaces while keeping outer quotes so
 *   call parsers can still distinguish string literals from variable identifiers.
 * - Nested `${...}` template expressions inside both regular and raw strings are
 *   lexed as Kotlin code (preserving nested quotes, lambdas, comments, and
 *   multi-line interpolations) while replacing `${` and the matching `}` with spaces.
 */
export function lexKotlin(source) {
  const chars = source.split("");
  const n = chars.length;
  const lineStarts = [0];
  for (let i = 0; i < n; i += 1) {
    if (chars[i] === "\n") lineStarts.push(i + 1);
  }
  const rawLines = source.split(/\r?\n/);
  const lineComments = new Map();
  const commentOnlyLines = new Set();

  // Lexical nesting stack:
  // - { type: "string", raw: boolean }
  // - { type: "templateExpr", braceDepth: number }
  const stack = [];
  let i = 0;
  let lineNumber = 1;
  let blockDepth = 0;

  while (i < n) {
    const ch = chars[i];
    const nxt = i + 1 < n ? chars[i + 1] : "";

    if (blockDepth > 0) {
      if (ch === "/" && nxt === "*") {
        blockDepth += 1;
        chars[i] = " ";
        chars[i + 1] = " ";
        i += 2;
      } else if (ch === "*" && nxt === "/") {
        blockDepth -= 1;
        chars[i] = " ";
        chars[i + 1] = " ";
        i += 2;
      } else {
        if (ch === "\n") lineNumber += 1;
        else if (ch !== "\r") chars[i] = " ";
        i += 1;
      }
      continue;
    }

    const top = stack.length > 0 ? stack[stack.length - 1] : null;

    if (top && top.type === "string") {
      if (top.raw) {
        if (ch === '"' && source.slice(i, i + 3) === '"""') {
          while (i + 3 < n && chars[i + 3] === '"') {
            chars[i] = " ";
            i += 1;
          }
          i += 3;
          stack.pop();
          continue;
        }
        if (ch === "$" && nxt === "{") {
          chars[i] = " ";
          chars[i + 1] = " ";
          i += 2;
          stack.push({ type: "templateExpr", braceDepth: 0 });
          continue;
        }
        if (ch === "\n") lineNumber += 1;
        else if (ch !== "\r") chars[i] = " ";
        i += 1;
        continue;
      }

      if (ch === "\\") {
        chars[i] = " ";
        if (i + 1 < n && chars[i + 1] !== "\n" && chars[i + 1] !== "\r") {
          chars[i + 1] = " ";
          i += 2;
        } else {
          i += 1;
        }
        continue;
      }
      if (ch === '"') {
        i += 1;
        stack.pop();
        continue;
      }
      if (ch === "$" && nxt === "{") {
        chars[i] = " ";
        chars[i + 1] = " ";
        i += 2;
        stack.push({ type: "templateExpr", braceDepth: 0 });
        continue;
      }
      if (ch === "\n") {
        // Recover cleanly from an unterminated single-line string literal.
        lineNumber += 1;
        i += 1;
        stack.pop();
        continue;
      }
      if (ch !== "\r") chars[i] = " ";
      i += 1;
      continue;
    }

    // Code mode (top-level or inside a `${...}` template expression)
    if (ch === "/" && nxt === "/") {
      const start = i;
      let j = i;
      while (j < n && chars[j] !== "\n" && chars[j] !== "\r") {
        chars[j] = " ";
        j += 1;
      }
      const commentText = source.slice(start, j);
      lineComments.set(lineNumber, commentText);
      const prefix = source.slice(lineStarts[lineNumber - 1], start);
      if (/^[ \t]*$/.test(prefix)) commentOnlyLines.add(lineNumber);
      i = j;
      continue;
    }

    if (ch === "/" && nxt === "*") {
      blockDepth += 1;
      chars[i] = " ";
      chars[i + 1] = " ";
      i += 2;
      continue;
    }

    if (ch === '"' && source.slice(i, i + 3) === '"""') {
      i += 3;
      stack.push({ type: "string", raw: true });
      continue;
    }

    if (ch === '"') {
      i += 1;
      stack.push({ type: "string", raw: false });
      continue;
    }

    if (ch === "'") {
      let j = i + 1;
      while (j < n) {
        if (chars[j] === "\\") {
          chars[j] = " ";
          if (j + 1 < n && chars[j + 1] !== "\n" && chars[j + 1] !== "\r") {
            chars[j + 1] = " ";
            j += 2;
          } else {
            j += 1;
          }
          continue;
        }
        if (chars[j] === "'") {
          j += 1;
          break;
        }
        if (chars[j] === "\n") {
          lineNumber += 1;
          j += 1;
          break;
        }
        if (chars[j] !== "\r") chars[j] = " ";
        j += 1;
      }
      i = j;
      continue;
    }

    if (top && top.type === "templateExpr") {
      if (ch === "{") {
        top.braceDepth += 1;
        i += 1;
        continue;
      }
      if (ch === "}") {
        if (top.braceDepth > 0) {
          top.braceDepth -= 1;
          i += 1;
        } else {
          chars[i] = " ";
          i += 1;
          stack.pop();
        }
        continue;
      }
    }

    if (ch === "\n") lineNumber += 1;
    i += 1;
  }

  const code = chars.join("");
  const codeLines = code.split(/\r?\n/);
  const importOrPackageLines = new Set();
  for (let idx = 0; idx < codeLines.length; idx += 1) {
    if (/^\s*(?:import|package)\s+/.test(codeLines[idx])) {
      importOrPackageLines.add(idx + 1);
    }
  }

  return {
    source,
    code,
    rawLines,
    lineStarts,
    lineComments,
    commentOnlyLines,
    importOrPackageLines
  };
}

export function offsetToLineCol(lineStarts, offset) {
  let lo = 0;
  let hi = lineStarts.length - 1;
  while (lo <= hi) {
    const mid = (lo + hi) >> 1;
    if (lineStarts[mid] <= offset) lo = mid + 1;
    else hi = mid - 1;
  }
  const lineIdx = Math.max(0, hi);
  return { line: lineIdx + 1, column: offset - lineStarts[lineIdx] + 1 };
}

export function findMatchingDelimiter(code, openIndex, openChar, closeChar) {
  let depth = 0;
  for (let i = openIndex; i < code.length; i += 1) {
    const ch = code[i];
    if (ch === openChar) depth += 1;
    else if (ch === closeChar) {
      depth -= 1;
      if (depth === 0) return i;
    }
  }
  return -1;
}

export function matchBackwardDelimiter(code, closeIndex, openChar, closeChar) {
  let depth = 0;
  for (let i = closeIndex; i >= 0; i -= 1) {
    const ch = code[i];
    if (ch === closeChar) depth += 1;
    else if (ch === openChar) {
      depth -= 1;
      if (depth === 0) return i;
    }
  }
  return -1;
}

export function splitTopLevelArgs(text) {
  const args = [];
  let paren = 0;
  let brace = 0;
  let bracket = 0;
  let start = 0;
  for (let i = 0; i < text.length; i += 1) {
    const ch = text[i];
    if (ch === "(") paren += 1;
    else if (ch === ")") paren = Math.max(0, paren - 1);
    else if (ch === "{") brace += 1;
    else if (ch === "}") brace = Math.max(0, brace - 1);
    else if (ch === "[") bracket += 1;
    else if (ch === "]") bracket = Math.max(0, bracket - 1);
    else if (ch === "," && paren === 0 && brace === 0 && bracket === 0) {
      args.push(text.slice(start, i));
      start = i + 1;
    }
  }
  if (start < text.length) args.push(text.slice(start));
  return args;
}

export function readIdentifierBefore(code, pos) {
  let end = pos;
  while (end > 0 && /\s/.test(code[end - 1])) end -= 1;
  let start = end;
  while (start > 0 && /[A-Za-z0-9_.]/.test(code[start - 1])) start -= 1;
  const full = code.slice(start, end);
  const simple = full.includes(".") ? full.slice(full.lastIndexOf(".") + 1) : full;
  return { full, simple, start, end };
}

function findNamedArgBefore(code, openParen, pos) {
  let paren = 0;
  let brace = 0;
  let bracket = 0;
  let argStart = openParen + 1;
  for (let i = pos - 1; i > openParen; i -= 1) {
    const ch = code[i];
    if (ch === ")") paren += 1;
    else if (ch === "(") {
      if (paren > 0) paren -= 1;
    } else if (ch === "}") brace += 1;
    else if (ch === "{") {
      if (brace > 0) brace -= 1;
    } else if (ch === "]") bracket += 1;
    else if (ch === "[") {
      if (bracket > 0) bracket -= 1;
    } else if (ch === "," && paren === 0 && brace === 0 && bracket === 0) {
      argStart = i + 1;
      break;
    }
  }
  const segment = code.slice(argStart, pos);
  const match = segment.match(/^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=(?!=)/);
  return match ? match[1] : null;
}

export function findEnclosingCallContext(code, pos, maxDepth = 4) {
  const frames = [];
  const calls = [];
  const params = [];
  let cursor = pos;
  let paren = 0;
  let brace = 0;
  let bracket = 0;

  for (let i = pos - 1; i >= 0 && frames.length < maxDepth; i -= 1) {
    const ch = code[i];
    if (ch === ")") paren += 1;
    else if (ch === "(") {
      if (paren > 0) {
        paren -= 1;
      } else {
        const ident = readIdentifierBefore(code, i);
        const paramName = findNamedArgBefore(code, i, cursor);
        const callName = ident.simple && !["if", "when", "for", "while", "catch"].includes(ident.simple)
          ? ident.simple
          : null;
        if (callName || paramName) {
          frames.push({ call: callName, param: paramName });
          if (callName) calls.push(callName);
          if (paramName) params.push(paramName);
        }
        cursor = i;
      }
    } else if (ch === "}") {
      brace += 1;
    } else if (ch === "{") {
      if (brace > 0) brace -= 1;
      else break;
    } else if (ch === "]") {
      bracket += 1;
    } else if (ch === "[") {
      if (bracket > 0) bracket -= 1;
    }
  }

  return { frames, calls, params };
}

export function findEnclosingBlock(code, pos) {
  let depth = 0;
  for (let i = pos - 1; i >= 0; i -= 1) {
    const ch = code[i];
    if (ch === "}") depth += 1;
    else if (ch === "{") {
      if (depth === 0) {
        const close = findMatchingDelimiter(code, i, "{", "}");
        return { open: i, close: close >= 0 ? close : code.length };
      }
      depth -= 1;
    }
  }
  return null;
}

export function findBlockOwnerCall(code, blockOpen) {
  let i = blockOpen - 1;
  while (i >= 0 && /\s/.test(code[i])) i -= 1;
  if (i < 0) return { callName: null, callArgs: "", paramName: null };

  // Named lambda argument: e.g. leadingIcon = { Icon(...) }
  if (code[i] === "=") {
    const paramIdent = readIdentifierBefore(code, i);
    const enclosing = findEnclosingCallContext(code, i, 2);
    return {
      callName: enclosing.calls[0] || null,
      callArgs: "",
      paramName: paramIdent.simple || null
    };
  }

  // Trailing lambda after call(...) { ... }
  if (code[i] === ")") {
    let paren = 0;
    let openParen = -1;
    for (let j = i; j >= 0; j -= 1) {
      if (code[j] === ")") paren += 1;
      else if (code[j] === "(") {
        paren -= 1;
        if (paren === 0) {
          openParen = j;
          break;
        }
      }
    }
    if (openParen >= 0) {
      const ident = readIdentifierBefore(code, openParen);
      return {
        callName: ident.simple || null,
        callArgs: code.slice(openParen + 1, i),
        paramName: null
      };
    }
  }

  // Trailing lambda without parentheses: e.g. Box { ... }
  const ident = readIdentifierBefore(code, i + 1);
  return { callName: ident.simple || null, callArgs: "", paramName: null };
}

export function extractModifierChain(code, anchorStart, anchorEnd) {
  let start = anchorStart;

  // Walk backward only across chained receiver segments explicitly joined by ".".
  // This prevents non-"Modifier" identifiers (e.g. parameter `modifier.clickable {}`)
  // from swallowing the previous statement's closing `)` or `}` across a newline.
  while (start > 0) {
    let i = start - 1;
    while (i >= 0 && /\s/.test(code[i])) i -= 1;
    if (i < 0) break;

    if (code[start] !== ".") {
      if (code[i] !== ".") break;
      start = i;
      continue;
    }

    // Optional safe-call "?" immediately before "."
    if (code[i] === "?") {
      i -= 1;
      while (i >= 0 && /\s/.test(code[i])) i -= 1;
      if (i < 0) break;
    }

    let consumed = false;

    // Optional trailing lambda "{ ... }"
    if (code[i] === "}") {
      const openBrace = matchBackwardDelimiter(code, i, "{", "}");
      if (openBrace < 0) break;
      start = openBrace;
      consumed = true;
      i = openBrace - 1;
      while (i >= 0 && /\s/.test(code[i])) i -= 1;
    }

    // Optional call arguments or parenthesized expression "( ... )"
    if (i >= 0 && code[i] === ")") {
      const openParen = matchBackwardDelimiter(code, i, "(", ")");
      if (openParen < 0) break;
      start = openParen;
      consumed = true;
      i = openParen - 1;
      while (i >= 0 && /\s/.test(code[i])) i -= 1;
    }

    // Optional indexed receiver "[ ... ]"
    if (i >= 0 && code[i] === "]") {
      const openBracket = matchBackwardDelimiter(code, i, "[", "]");
      if (openBracket < 0) break;
      start = openBracket;
      consumed = true;
      i = openBracket - 1;
      while (i >= 0 && /\s/.test(code[i])) i -= 1;
    }

    // Receiver or chained method identifier
    if (i >= 0 && /[A-Za-z0-9_]/.test(code[i])) {
      let j = i;
      while (j > 0 && /[A-Za-z0-9_]/.test(code[j - 1])) j -= 1;
      const ident = code.slice(j, i + 1);
      start = j;
      consumed = true;
      if (ident === "Modifier") break;
      continue;
    }

    if (!consumed) break;
  }

  let end = anchorEnd;
  let lastKind = "ident";
  while (end < code.length) {
    let i = end;
    while (i < code.length && /\s/.test(code[i])) i += 1;
    if (i >= code.length) break;

    if (code[i] === "(" && lastKind === "ident") {
      const close = findMatchingDelimiter(code, i, "(", ")");
      if (close < 0) break;
      end = close + 1;
      lastKind = "paren";
      continue;
    }
    if (code[i] === "{" && (lastKind === "ident" || lastKind === "paren")) {
      const close = findMatchingDelimiter(code, i, "{", "}");
      if (close < 0) break;
      end = close + 1;
      lastKind = "brace";
      continue;
    }
    if (code[i] === ".") {
      let j = i + 1;
      while (j < code.length && /\s/.test(code[j])) j += 1;
      if (j < code.length && /[A-Za-z_]/.test(code[j])) {
        while (j < code.length && /[A-Za-z0-9_]/.test(code[j])) j += 1;
        end = j;
        lastKind = "ident";
        continue;
      }
    }
    break;
  }

  return code.slice(start, end);
}
