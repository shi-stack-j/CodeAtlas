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

/**
 * Tokenizes source code lines with persistent multi-line block-comment state.
 * Designed around Java first while supporting clean fallback highlighting for config/web files.
 */
export function tokenizeSourceLines(source, language, extension) {
  const lines = (source || '').split('\n');
  const keywords = resolveKeywordSet(language, extension);
  const lang = (language || extension || '').toLowerCase();
  const isMarkup = lang === 'xml' || lang === 'html';

  let inBlockComment = false;
  const tokenizedLines = [];

  for (const line of lines) {
    if (isMarkup) {
      tokenizedLines.push(tokenizeMarkupLine(line));
      continue;
    }

    const tokens = [];
    let i = 0;
    const len = line.length;

    while (i < len) {
      if (inBlockComment) {
        const endIdx = line.indexOf('*/', i);
        if (endIdx === -1) {
          tokens.push({ type: 'comment', text: line.slice(i) });
          i = len;
        } else {
          tokens.push({ type: 'comment', text: line.slice(i, endIdx + 2) });
          i = endIdx + 2;
          inBlockComment = false;
        }
        continue;
      }

      const ch = line[i];
      const next = line[i + 1];

      // Line comment
      if (ch === '/' && next === '/') {
        tokens.push({ type: 'comment', text: line.slice(i) });
        break;
      }

      // Block comment start
      if (ch === '/' && next === '*') {
        const endIdx = line.indexOf('*/', i + 2);
        if (endIdx === -1) {
          tokens.push({ type: 'comment', text: line.slice(i) });
          inBlockComment = true;
          break;
        } else {
          tokens.push({ type: 'comment', text: line.slice(i, endIdx + 2) });
          i = endIdx + 2;
          continue;
        }
      }

      // Hash comments in properties/yaml/shell/python
      if (ch === '#' && lang !== 'java') {
        tokens.push({ type: 'comment', text: line.slice(i) });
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
        tokens.push({ type: 'string', text: line.slice(i, j) });
        i = j;
        continue;
      }

      // Java annotations (@RestController, @GetMapping, etc.)
      if (ch === '@' && /[A-Za-z_]/.test(next || '')) {
        let j = i + 1;
        while (j < len && /[A-Za-z0-9_.]/.test(line[j])) j++;
        tokens.push({ type: 'annotation', text: line.slice(i, j) });
        i = j;
        continue;
      }

      // Numbers
      if (/[0-9]/.test(ch) && (i === 0 || !/[A-Za-z0-9_]/.test(line[i - 1]))) {
        let j = i + 1;
        while (j < len && /[0-9a-fA-FxX._lLfFdD]/.test(line[j])) j++;
        tokens.push({ type: 'number', text: line.slice(i, j) });
        i = j;
        continue;
      }

      // Identifiers / Keywords / Types
      if (/[A-Za-z_$]/.test(ch)) {
        let j = i + 1;
        while (j < len && /[A-Za-z0-9_$]/.test(line[j])) j++;
        const word = line.slice(i, j);
        if (keywords && keywords.has(word)) {
          tokens.push({ type: 'keyword', text: word });
        } else if (/^[A-Z][A-Za-z0-9_]*$/.test(word)) {
          tokens.push({ type: 'type', text: word });
        } else {
          tokens.push({ type: 'plain', text: word });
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
      tokens.push({
        type: /^\s+$/.test(chunk) ? 'plain' : 'operator',
        text: chunk,
      });
      i = j;
    }

    tokenizedLines.push(tokens);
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
