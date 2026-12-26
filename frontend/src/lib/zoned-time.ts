export function isValidDate(date: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) {
    return false;
  }
  const parsed = new Date(`${date}T00:00:00Z`);
  // an impossible day such as 2030-02-30 rolls over into the next month: that is how it is caught
  return !Number.isNaN(parsed.getTime()) && parsed.toISOString().startsWith(date);
}

export function isValidTime(time: string): boolean {
  return /^([01]\d|2[0-3]):[0-5]\d$/.test(time);
}

// how far the clocks of the zone are ahead of UTC at that moment, in milliseconds
function offsetMillis(utcMillis: number, timeZone: string): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone,
    hourCycle: 'h23',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  }).formatToParts(new Date(utcMillis));
  const value = (type: string): number => Number(parts.find((part) => part.type === type)?.value);
  const asUtc = Date.UTC(
    value('year'),
    value('month') - 1,
    value('day'),
    value('hour'),
    value('minute'),
    value('second'),
  );
  return asUtc - Math.floor(utcMillis / 1000) * 1000;
}

/** "2030-06-03" and "09:00" on the clocks of Asia/Yangon is the instant 2030-06-03T02:30:00Z. */
export function zonedToUtc(date: string, time: string, timeZone: string): Date {
  const [year, month, day] = date.split('-').map(Number);
  const [hour, minute] = time.split(':').map(Number);
  const wanted = Date.UTC(year, month - 1, day, hour, minute);
  let result = wanted - offsetMillis(wanted, timeZone);
  // the offset can differ at the moment that was just found (daylight saving time): look once more
  result = wanted - offsetMillis(result, timeZone);
  return new Date(result);
}