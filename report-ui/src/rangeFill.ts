import type { Directive } from 'vue';

/** The part of a slider track up to the value is drawn in the accent: the CSS reads `--fill` (a percentage). */
function fill(el: HTMLInputElement): void {
  const min = Number(el.min || 0);
  const max = Number(el.max || 100);
  const share = max > min ? ((Number(el.value) - min) / (max - min)) * 100 : 0;
  el.style.setProperty('--fill', `${Math.min(100, Math.max(0, share))}%`);
}

export const vFill: Directive<HTMLInputElement> = {
  mounted(el) {
    fill(el);
    el.addEventListener('input', () => fill(el));
  },
  updated: fill
};
