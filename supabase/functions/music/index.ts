// music: reads a shared song link and looks it up, says what is switched on, and asks a person's own Spotify
// (docs/design/14-music.md 4.4, 7).
// SPOTIFY_CLIENT_ID, SPOTIFY_CLIENT_SECRET and YOUTUBE_API_KEY are optional; without them names and covers come from oEmbed.
import { createBackend } from '../_shared/backend.ts';
import { handleMusic, Music } from '../_shared/music.ts';
import { accountAction, SpotifyAccounts, syncPlaylists } from '../_shared/spotify_account.ts';

const keys = {
  spotifyId: Deno.env.get('SPOTIFY_CLIENT_ID'),
  spotifySecret: Deno.env.get('SPOTIFY_CLIENT_SECRET'),
  youtubeKey: Deno.env.get('YOUTUBE_API_KEY'),
};
// one of each per instance: Spotify's tokens are reused across requests
const music = new Music(keys, (input, init) => fetch(input, init), () => Date.now());
const accounts = new SpotifyAccounts(keys, (input, init) => fetch(input, init), () => Date.now());

Deno.serve((req) => {
  const backend = createBackend(Deno.env.get('SUPABASE_URL') ?? '', Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '');
  if (req.headers.has('x-flove-hook')) {
    return syncPlaylists(req, accounts, { backend, keys, hookSecret: Deno.env.get('PUSH_HOOK_SECRET') });
  }
  return handleMusic(req, music, { backend, keys, account: (body, user) => accountAction(body, user, accounts, { backend, keys }) });
});
