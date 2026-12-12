/** One format for every time in the report: `2026-12-06 18:30:42`, the local time of the machine that ran the analysis. */
export function formatTime(iso: string): string {
  const match = /^(\d{4}-\d{2}-\d{2})[T ](\d{2}:\d{2}:\d{2})/.exec(iso);
  return match ? `${match[1]} ${match[2]}` : iso;
}
