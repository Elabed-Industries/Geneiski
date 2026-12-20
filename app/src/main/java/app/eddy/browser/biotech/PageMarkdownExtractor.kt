package app.eddy.browser.biotech

/**
 * Lightweight DOM-to-Markdown extractor used by the STARK BioGen AI Agent
 * to inspect open scientific literature and database pages inside the active WebView tab.
 */
object PageMarkdownExtractor {

    const val HTML_TO_MARKDOWN_JS: String = """
(function() {
    function toMd(el, depth, children, cells) {
        if (!el) return '';
        if (el.nodeType === 3) return el.textContent || '';
        if (el.nodeType !== 1) return '';
        if (depth === 128) {
            var stack = [{ node: el, kids: el.childNodes || [], index: 0, children: '', cells: [] }];
            while (stack.length) {
                var frame = stack[stack.length - 1];
                if (frame.index < frame.kids.length) {
                    var child = frame.kids[frame.index++];
                    if (child.nodeType === 3) frame.children += child.textContent || '';
                    else if (child.nodeType === 1) stack.push({ node: child, kids: child.childNodes || [], index: 0, children: '', cells: [] });
                    continue;
                }
                var out = toMd(frame.node, -1, frame.children, frame.cells);
                stack.pop();
                if (!stack.length) return out;
                var parent = stack[stack.length - 1];
                parent.children += out;
                parent.cells.push(out);
            }
        }
        var tag = (el.tagName || '').toLowerCase();
        if (tag === 'script' || tag === 'style' || tag === 'noscript' || tag === 'link' || tag === 'meta' || tag === 'svg') return '';
        if (depth !== -1) {
            children = '';
            cells = tag === 'tr' ? [] : null;
            var cn = el.childNodes || [];
            for (var i = 0; i < cn.length; i++) {
                var converted = toMd(cn[i], depth + 1);
                children += converted;
                if (cells && cn[i].nodeType === 1) cells.push(converted);
            }
        }
        children = children.replace(/\n{3,}/g, '\n\n');
        switch(tag) {
            case 'h1': return '\n# ' + children.trim() + '\n\n';
            case 'h2': return '\n## ' + children.trim() + '\n\n';
            case 'h3': return '\n### ' + children.trim() + '\n\n';
            case 'h4': return '\n#### ' + children.trim() + '\n\n';
            case 'h5': return '\n##### ' + children.trim() + '\n\n';
            case 'h6': return '\n###### ' + children.trim() + '\n\n';
            case 'p': return '\n' + children.trim() + '\n\n';
            case 'br': return '\n';
            case 'hr': return '\n---\n\n';
            case 'strong': case 'b': return '**' + children + '**';
            case 'em': case 'i': return '*' + children + '*';
            case 'code': return '`' + children + '`';
            case 'pre': return '\n```\n' + children + '\n```\n\n';
            case 'blockquote': return '\n> ' + children.trim().replace(/\n/g, '\n> ') + '\n\n';
            case 'a':
                var href = el.href || el.getAttribute('href') || '';
                if (href && children.trim()) return '[' + children.trim() + '](' + href + ')';
                return children;
            case 'ul': case 'ol':
                return '\n' + children + '\n';
            case 'li':
                var listParent = el.parentNode;
                var isOrdered = listParent && listParent.tagName && listParent.tagName.toLowerCase() === 'ol';
                var bullet = isOrdered ? '1. ' : '- ';
                return bullet + children.trim() + '\n';
            case 'table': return '\n' + children + '\n';
            case 'thead': case 'tbody': case 'tfoot': return children;
            case 'tr':
                for (var j = 0; j < cells.length; j++) cells[j] = cells[j].trim();
                return '| ' + cells.join(' | ') + ' |\n';
            case 'th': case 'td': return children;
            case 'div': case 'section': case 'article': case 'main': case 'aside': case 'nav': case 'header': case 'footer':
                return '\n' + children;
            default: return children;
        }
    }
    var body = document.body || document.documentElement;
    var md = toMd(body, 0);
    md = md.replace(/\n{3,}/g, '\n\n').trim();
    return md;
})()
"""

    /** Safely decodes a JSON-encoded string or primitive returned by `WebView.evaluateJavascript`. */
    fun decodeJsResult(raw: String?): String {
        if (raw == null || raw == "null") return ""
        if (raw.length < 2 || raw.first() != '"' || raw.last() != '"') return raw
        val sb = StringBuilder(raw.length)
        var i = 1
        val end = raw.length - 1
        while (i < end) {
            val c = raw[i++]
            if (c == '\\' && i < end) {
                when (val esc = raw[i++]) {
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (i + 4 <= end) {
                        val code = raw.substring(i, i + 4).toIntOrNull(16)
                        if (code != null) {
                            sb.append(code.toChar())
                            i += 4
                        } else {
                            sb.append("\\u")
                        }
                    } else {
                        sb.append("\\u")
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }
}
