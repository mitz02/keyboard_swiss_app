import { supabase } from './supabase';

/** Random 4-char code matching the DB check constraint: ^[A-Z0-9]{4}$ */
function randomKoraId(): string {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = '';
  for (let i = 0; i < 4; i++) {
    out += alphabet[Math.floor(Math.random() * alphabet.length)];
  }
  return out;
}

/**
 * Makes sure the signed-in user has a row in `vendors`.
 * vendors.id == auth.users.id, and every payments table FKs to it,
 * so virtual-account creation fails without this row.
 * RLS policy `vendors_insert_self` allows inserting only your own row.
 */
export async function ensureVendorProfile(): Promise<void> {
  const {
    data: { user },
  } = await supabase.auth.getUser();
  if (!user) return;

  const { data: existing } = await supabase
    .from('vendors')
    .select('id')
    .eq('id', user.id)
    .maybeSingle();
  if (existing) return;

  const fullName =
    (typeof user.user_metadata?.full_name === 'string' && user.user_metadata.full_name.trim()) ||
    user.email?.split('@')[0] ||
    'Vendor';

  // kora_id is unique — retry a few times on the (unlikely) collision.
  for (let attempt = 0; attempt < 5; attempt++) {
    const { error } = await supabase.from('vendors').insert({
      id: user.id,
      kora_id: randomKoraId(),
      full_name: fullName,
      phone: null,
      business_name: null,
    });
    if (!error) return;
    if (error.code === '23505') {
      // Unique violation: either our own row landed (race) or kora_id collided.
      const { data: now } = await supabase
        .from('vendors')
        .select('id')
        .eq('id', user.id)
        .maybeSingle();
      if (now) return;
      continue;
    }
    console.warn('ensureVendorProfile:', error.message);
    return;
  }
}
