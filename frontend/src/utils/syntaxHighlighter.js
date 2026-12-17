const JAVA_KEYWORDS = new Set([
  'abstract', 'assert', 'boolean', 'break', 'byte', 'case', 'catch', 'char', 'class',
  'const', 'continue', 'default', 'do', 'double', 'else', 'enum', 'extends', 'final',
  'finally', 'float', 'for', 'goto', 'if', 'implements', 'import', 'instanceof', 'int',
  'interface', 'long', 'native', 'new', 'package', 'private', 'protected', 'public',
  'record', 'return', 'sealed', 'non-sealed', 'permits', 'short', 'static', 'strictfp',
  'super', 'switch', 'synchronized', 'this', 'throw', 'throws', 'transient', 'try',
  'var', 'void', 'volatile', 'while', 'yield', 'true', 'false', 'null',
]);

const GENERIC_KEYWORDS = new Set([
  'import', 'export', 'from', 'const', 'let', 'var', 'function', 'return', 'if', 'else',
  'for', 'while', 'switch', 'case', 'default', 'class', 'extends', 'async', 'await',
  'try', 'catch', 'throw', 'new', 'true', 'false', 'null', 'undefined', 'select',
  'from', 'where', 'create', 'table', 'constraint', 'primary', 'key', 'foreign',
  'references', 'index', 'on', 'delete', 'cascade', 'not', 'and', 'or', 'as',
]);

const TOKEN_CLASSES = {
  plain: 'text-slate-200',
  keyword: 'text-indigo-300 font-medium',
  annotation: 'text-amber-300',
  type: 'text-blue-300',
  string: 'text-emerald-300',
  comment: 'text-slate-500 italic',
  number: 'text-purple-300',
  operator: 'text-slate-400',
};

function resolveKeywordSet(language, extension) {
  const lang = (language || extension || '').toLowerCase();
  if (lang === 'java' || lang === 'kotlin' || lang === 'groovy') {
    return JAVA_KEYWORDS;
  }
  if (lang === 'xml' || lang === 'html') {
    return null;
  }
  return GENERIC_KEYWORDS;
}

function pushToken(tokens, type, text) {
  if (!text) return;
  const last = tokens[tokens.length - 1];
  if (last && last.type === type) {
    last.text += text;
  } else {
    tokens.push({ type, text });
  }
}

/**
 * Tokenizes source code lines with persistent multi-line block-comment state.
 * Merges adjacent tokens of identical type to minimize DOM span nodes.
 */
export function tokenizeSourceLines(source, language, extension) {
  const lines = (source || '').split('\n');
  const keywords = resolveKeywordSet(language, extension);
  const lang = (language || extension || '').toLowerCase();
  const isMarkup = lang === 'xml' || lang === 'html';

  let inBlockComment = false;
  const tokenizedLines = new Array(lines.length);

  for (let lineIdx = 0; lineIdx < lines.length; lineIdx += 1) {
    const line = lines[lineIdx];
    if (isMarkup) {
      tokenizedLines[lineIdx] = tokenizeMarkupLine(line);
      continue;
    }

    const tokens = [];
    let i = 0;
    const len = line.length;

    while (i < len) {
      if (inBlockComment) {
        const endIdx = line.indexOf('*/', i);
        if (endIdx === -1) {
          pushToken(tokens, 'comment', line.slice(i));
          i = len;
        } else {
          pushToken(tokens, 'comment', line.slice(i, endIdx + 2));
          i = endIdx + 2;
          inBlockComment = false;
        }
        continue;
      }

      const ch = line[i];
      const next = line[i + 1];

      // Line comment
      if (ch === '/' && next === '/') {
        pushToken(tokens, 'comment', line.slice(i));
        break;
      }

      // Block comment start
      if (ch === '/' && next === '*') {
        const endIdx = line.indexOf('*/', i + 2);
        if (endIdx === -1) {
          pushToken(tokens, 'comment', line.slice(i));
          inBlockComment = true;
          break;
        } else {
          pushToken(tokens, 'comment', line.slice(i, endIdx + 2));
          i = endIdx + 2;
          continue;
        }
      }

      // Hash comments in properties/yaml/shell/python
      if (ch === '#' && lang !== 'java') {
        pushToken(tokens, 'comment', line.slice(i));
        break;
      }

      // Strings and char literals
      if (ch === '"' || ch === "'") {
        const quote = ch;
        let j = i + 1;
        while (j < len) {
          if (line[j] === '\\') {
            j += 2;
            continue;
          }
          if (line[j] === quote) {
            j += 1;
            break;
          }
          j += 1;
        }
        pushToken(tokens, 'string', line.slice(i, j));
        i = j;
        continue;
      }

      // Java annotations (@RestController, @GetMapping, etc.)
      if (ch === '@' && /[A-Za-z_]/.test(next || '')) {
        let j = i + 1;
        while (j < len && /[A-Za-z0-9_.]/.test(line[j])) j++;
        pushToken(tokens, 'annotation', line.slice(i, j));
        i = j;
        continue;
      }

      // Numbers
      if (/[0-9]/.test(ch) && (i === 0 || !/[A-Za-z0-9_]/.test(line[i - 1]))) {
        let j = i + 1;
        while (j < len && /[0-9a-fA-FxX._lLfFdD]/.test(line[j])) j++;
        pushToken(tokens, 'number', line.slice(i, j));
        i = j;
        continue;
      }

      // Identifiers / Keywords / Types
      if (/[A-Za-z_$]/.test(ch)) {
        let j = i + 1;
        while (j < len && /[A-Za-z0-9_$]/.test(line[j])) j++;
        const word = line.slice(i, j);
        if (keywords && keywords.has(word)) {
          pushToken(tokens, 'keyword', word);
        } else if (/^[A-Z][A-Za-z0-9_]*$/.test(word)) {
          pushToken(tokens, 'type', word);
        } else {
          pushToken(tokens, 'plain', word);
        }
        i = j;
        continue;
      }

      // Whitespace or punctuation
      let j = i + 1;
      while (
        j < len &&
        !/[A-Za-z0-9_$"'@#/]/.test(line[j])
      ) {
        j++;
      }
      const chunk = line.slice(i, j);
      pushToken(tokens, /^\s+$/.test(chunk) ? 'plain' : 'operator', chunk);
      i = j;
    }

    tokenizedLines[lineIdx] = tokens;
  }

  return tokenizedLines;
}

function tokenizeMarkupLine(line) {
  const tokens = [];
  const regex = /(<!--[\s\S]*?-->|<\/?[A-Za-z0-9:._-]+|\/?>|"[^"]*")/g;
  let lastIndex = 0;
  let match;

  while ((match = regex.exec(line)) !== null) {
    if (match.index > lastIndex) {
      tokens.push({ type: 'plain', text: line.slice(lastIndex, match.index) });
    }
    const value = match[0];
    if (value.startsWith('<!--')) {
      tokens.push({ type: 'comment', text: value });
    } else if (value.startsWith('"')) {
      tokens.push({ type: 'string', text: value });
    } else {
      tokens.push({ type: 'type', text: value });
    }
    lastIndex = regex.lastIndex;
  }

  if (lastIndex < line.length) {
    tokens.push({ type: 'plain', text: line.slice(lastIndex) });
  }

  return tokens;
}

export function getTokenClassName(type) {
  return TOKEN_CLASSES[type] || TOKEN_CLASSES.plain;
}
