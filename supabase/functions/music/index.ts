// music: reads a shared song link and looks it up, and says what is switched on (docs/design/14-music.md 4.4).
// SPOTIFY_CLIENT_ID, SPOTIFY_CLIENT_SECRET and YOUTUBE_API_KEY are optional; without them names and covers come from oEmbed.
import { createBackend } from '../_shared/backend.ts';
import { handleMusic, Music } from '../_shared/music.ts';

const keys = {
  spotifyId: Deno.env.get('SPOTIFY_CLIENT_ID'),
  spotifySecret: Deno.env.get('SPOTIFY_CLIENT_SECRET'),
  youtubeKey: Deno.env.get('YOUTUBE_API_KEY'),
};
// one per instance: Spotify's token is reused across requests
const music = new Music(keys, (input, init) => fetch(input, init), () => Date.now());

Deno.serve((req) => {
  const backend = createBackend(Deno.env.get('SUPABASE_URL') ?? '', Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '');
  return handleMusic(req, music, { backend, keys });
});
