function escapeHtml(value) {
  return String(value)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#039;');
}

function highlightClojure(code) {
  const tokenPattern = /(?<comment>;[^\n]*)|(?<string>"(?:\\[\s\S]|[^"\\])*")|(?<keyword>::?[^\s()\[\]{}";]+)|(?<number>-?\d+(?:\.\d+)?)(?![\w-])|(?<literal>\b(?:true|false|nil)\b(?![\w?-]))|(?<identifier>[A-Za-z_*+!?<>=-][^\s()\[\]{}";]*)|(?<punctuation>[()\[\]{}])/g;
  let html = '';
  let lastIndex = 0;

  for (const match of String(code).matchAll(tokenPattern)) {
    html += escapeHtml(String(code).slice(lastIndex, match.index));
    const type = Object.keys(match.groups).find(key => match.groups[key] !== undefined);
    let tokenType = type;
    if (type === 'identifier') {
      const prefix = String(code).slice(0, match.index).replace(/\s+$/, '');
      tokenType = prefix.endsWith('(') ? 'function' : 'symbol';
    }
    html += `<span class="tok-${tokenType}">${escapeHtml(match[0])}</span>`;
    lastIndex = match.index + match[0].length;
  }

  return html + escapeHtml(String(code).slice(lastIndex));
}

if (typeof module !== 'undefined' && module.exports) {
  module.exports = { highlightClojure };
}
