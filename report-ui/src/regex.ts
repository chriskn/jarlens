/** Compiles the text of the regex filter; null for empty text, `error` set for text that is no regex. */
export function compileRegex(text: string): { regex: RegExp | null; error: boolean } {
  if (text === '') {
    return { regex: null, error: false };
  }
  try {
    return { regex: new RegExp(text, 'i'), error: false };
  } catch {
    return { regex: null, error: true };
  }
}

export function matches(regex: RegExp | null, value: unknown): boolean {
  return regex === null || regex.test(value == null ? '' : String(value));
}
