/**
 * Cross-channel de-duplication for announced payments.
 *
 * A single credit can reach the app through Supabase realtime, the 10s poll,
 * a foreground push, or a tap on the notification shade. They all call
 * `markAnnounced` with the same transaction reference, so the vendor is only
 * told (toast + voice) once.
 */
const MAX_TRACKED = 500;
const announced = new Set<string>();
const order: string[] = [];

export function hasAnnounced(id: string): boolean {
  return announced.has(id);
}

export function markAnnounced(id: string): void {
  if (!id || announced.has(id)) return;
  announced.add(id);
  order.push(id);
  if (order.length > MAX_TRACKED) {
    const oldest = order.shift();
    if (oldest) announced.delete(oldest);
  }
}
