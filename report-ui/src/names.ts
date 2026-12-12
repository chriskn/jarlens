/** A name of a class, package or method of at most this many characters is shown whole. */
const MAX_NAME = 52;

export function shorten(text: string, max = MAX_NAME): string {
  if (text.length <= max) {
    return text;
  }
  const tail = Math.ceil((max - 1) * 0.6);
  return `${text.slice(0, max - 1 - tail)}…${text.slice(text.length - tail)}`;
}
