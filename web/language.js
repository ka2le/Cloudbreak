// Keep presentation local. API parameters, saved names and point keys are language-independent.
export let language = 'en';
export function setLanguage(code) { language = code === 'sv' ? 'sv' : 'en'; }
export const t = (english, svenska) => language === 'sv' ? svenska : english;

const originals = new WeakMap();
export function translatePage() {
  document.documentElement.lang = language;
  for (const element of document.querySelectorAll('[data-sv], [data-sv-label], [data-sv-placeholder]')) {
    if (!originals.has(element)) originals.set(element, {
      text: element.textContent, label: element.getAttribute('aria-label'), placeholder: element.placeholder
    });
    const english = originals.get(element);
    if (element.dataset.sv) element.textContent = t(english.text, element.dataset.sv);
    if (element.dataset.svLabel) element.setAttribute('aria-label', t(english.label, element.dataset.svLabel));
    if (element.dataset.svPlaceholder) element.placeholder = t(english.placeholder, element.dataset.svPlaceholder);
  }
}
