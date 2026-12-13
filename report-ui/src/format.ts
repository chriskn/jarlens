// One way to write a number, a share, a plural and a rule in the texts of the report.

/** A count with a thousands separator: 4,712. */
export const count = (n: number): string => n.toLocaleString('en');

/** A share in percent with one decimal and no space: 68.7%. */
export const percent = (value: number): string => `${(Math.round(value * 10) / 10).toFixed(1)}%`;

/** A count with its noun: `1 class`, `3 classes`. Both forms are given, so no word is guessed. */
export const plural = (n: number, one: string, many: string): string => `${count(n)} ${n === 1 ? one : many}`;

/** A rule of the thresholds as people read it: `>= 20` is `≥ 20`, `<= 10` is `≤ 10`, `else` is `otherwise`. */
export const rule = (text: string): string => text.replace(/>=/g, '≥').replace(/<=/g, '≤').replace(/\belse\b/g, 'otherwise');

/** The order or filter of a list of the summary: the rule notation, and a product written with the times sign. */
export const definition = (text: string): string => rule(text).replace(/ x /g, ' × ');
