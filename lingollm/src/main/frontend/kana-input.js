// Kana input (KanaInput.java): a vaadin-text-field or vaadin-text-area with the attribute kana-input turns typed
// romaji into kana as it is typed. The table comes from the server (property kanaTable, RomajiKana.tableJson) and the
// rules are those of RomajiKana.toKana: lower case to hiragana, a word from a capital on (Tokyo, TV) stays Latin with
// the - . , right after it, a doubled consonant to っ, nn / n' / n before a consonant to ん; while typing, a romaji at
// the end that may still grow stays.
const MAX_KEY = 4;

function isVowel(c) {
    return c.length === 1 && 'aiueo'.includes(c);
}

function isLetter(c) {
    return c.length === 1 && ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'));
}

// the end of the Latin text that starts with a capital at i (the capital and the letters and ' after it), -1 when
// the character at i is not a capital
function capitalWordEnd(text, i) {
    const c = text[i];
    if (!(c >= 'A' && c <= 'Z')) {
        return -1;
    }
    let end = i + 1;
    while (end < text.length && (isLetter(text[end]) || text[end] === "'")) {
        end++;
    }
    return end;
}

function toKana(text, table, typing) {
    let out = '';
    let i = 0;
    const length = text.length;
    while (i < length) {
        const c = text[i];
        const capitalEnd = capitalWordEnd(text, i);
        if (capitalEnd >= 0) {
            out += text.substring(i, capitalEnd);
            i = capitalEnd;
            continue;
        }
        if (!isLetter(c) && out.length > 0 && isLetter(out[out.length - 1])) {
            // punctuation after a word that stayed Latin stays too
            out += c;
            i++;
            continue;
        }
        const next = i + 1 < length ? text[i + 1] : '';
        if (c === 'n' && !isVowel(next) && next !== 'y') {
            if (next === "'") {
                out += 'ん';
                i += 2;
            } else if (next === 'n') {
                const after = i + 2 < length ? text[i + 2] : '';
                if (after === '' && typing) {
                    out += text.substring(i);
                    break;
                }
                out += 'ん';
                i += isVowel(after) || after === 'y' ? 1 : 2;
            } else if (next === '') {
                out += typing ? c : 'ん';
                i++;
            } else {
                out += 'ん';
                i++;
            }
            continue;
        }
        const third = i + 2 < length ? text[i + 2] : '';
        const tch = c === 't' && next === 'c' && third === 'h';
        if (tch || (c >= 'a' && c <= 'z' && !isVowel(c) && c === next)) {
            out += 'っ';
            i++;
            continue;
        }
        let match = null;
        let matched = 0;
        for (let size = Math.min(MAX_KEY, length - i); size > 0; size--) {
            const kana = table[text.substring(i, i + size)];
            if (kana !== undefined) {
                match = kana;
                matched = size;
                break;
            }
        }
        if (match !== null) {
            out += match;
            i += matched;
        } else {
            out += c;
            i++;
        }
    }
    return out;
}

function convert(field, input, typing) {
    let table = field.__kanaTable;
    if (!table) {
        try {
            table = JSON.parse(field.kanaTable || '{}');
        } catch (e) {
            table = {};
        }
        field.__kanaTable = table;
    }
    const value = input.value;
    const converted = toKana(value, table, typing);
    if (converted !== value) {
        // the caret stays where it was, counted from the end
        const fromEnd = value.length - (input.selectionEnd ?? value.length);
        input.value = converted;
        const caret = Math.max(0, converted.length - fromEnd);
        input.setSelectionRange(caret, caret);
        input.dispatchEvent(new Event('input', {bubbles: true}));
    }
}

function bind(field) {
    if (field.__kanaBound) {
        return;
    }
    const input = field.querySelector('input, textarea');
    if (!input) {
        return;
    }
    field.__kanaBound = true;
    input.addEventListener('input', (event) => {
        if (!event.isComposing && field.hasAttribute('kana-input')) {
            convert(field, input, true);
        }
    });
    // the whole answer when it is sent (Enter, leaving the field): a trailing n becomes ん
    field.addEventListener('change', () => {
        if (field.hasAttribute('kana-input')) {
            convert(field, input, false);
        }
    }, true);
    field.addEventListener('keydown', (event) => {
        if (event.key === 'Enter' && field.hasAttribute('kana-input')) {
            convert(field, input, false);
        }
    }, true);
}

function scan(root) {
    root.querySelectorAll?.('[kana-input]').forEach(bind);
}

new MutationObserver((mutations) => {
    for (const mutation of mutations) {
        if (mutation.type === 'attributes') {
            bind(mutation.target);
        }
        mutation.addedNodes.forEach((node) => {
            if (node.nodeType === Node.ELEMENT_NODE) {
                if (node.hasAttribute('kana-input')) {
                    bind(node);
                }
                scan(node);
            }
        });
    }
}).observe(document.documentElement, {childList: true, subtree: true, attributes: true,
    attributeFilter: ['kana-input']});
scan(document);
