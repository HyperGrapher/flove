-- M05: starter set of 40 questions, English and German (docs/plan/M05-daily-questions.md).
-- Hand-written; the content pipeline of M06 takes over from here and upserts on `key`.
insert into public.question_categories (slug, sort) values ('light-everyday', 1), ('deep-dreams', 2);

with q as (insert into public.questions (key, category, depth, kind) values ('breakfast_sunday', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What would {partner} pick for a lazy Sunday breakfast?', array['Pancakes','Eggs and toast','Fruit and yogurt','Just coffee']::text[]),
  ('de', 'Was würde {partner} sich für ein gemütliches Sonntagsfrühstück aussuchen?', array['Pfannkuchen','Eier und Toast','Obst und Joghurt','Nur Kaffee']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('movie_night', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which movie night would {partner} choose?', array['A comedy','A thriller','A romance','An old favourite']::text[]),
  ('de', 'Welchen Filmabend würde {partner} wählen?', array['Eine Komödie','Einen Thriller','Eine Liebesgeschichte','Einen alten Lieblingsfilm']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('free_saturday', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'How would {partner} most like to spend a free Saturday?', array['Out exploring','Cozy at home','With friends','Doing a hobby']::text[]),
  ('de', 'Wie würde {partner} einen freien Samstag am liebsten verbringen?', array['Unterwegs sein','Gemütlich zu Hause','Mit Freunden','Beim Hobby']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('late_snack', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What would {partner} grab as a late-night snack?', array['Something sweet','Something salty','Leftovers','Nothing, straight to bed']::text[]),
  ('de', 'Was würde {partner} sich als Snack spätabends schnappen?', array['Etwas Süßes','Etwas Salziges','Reste vom Essen','Nichts, ab ins Bett']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('favourite_season', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which season is {partner}''s favourite?', array['Spring','Summer','Autumn','Winter']::text[]),
  ('de', 'Welche Jahreszeit mag {partner} am liebsten?', array['Frühling','Sommer','Herbst','Winter']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('mornings', 'light-everyday', 1, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'How is {partner} in the morning?', array['Up with the sun','Needs a slow start','Snooze, snooze, snooze','Not a morning person at all']::text[]),
  ('de', 'Wie ist {partner} morgens drauf?', array['Früh und munter','Braucht einen langsamen Start','Schlummertaste, immer wieder','Kein bisschen Morgenmensch']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('after_stress', 'light-everyday', 2, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What helps {partner} most after a stressful day?', array['Quiet time alone','A long talk','A walk outside','A hug and a show']::text[]),
  ('de', 'Was hilft {partner} nach einem stressigen Tag am meisten?', array['Ruhe für sich','Ein langes Gespräch','Ein Spaziergang','Eine Umarmung und eine Serie']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('proud_of', 'light-everyday', 2, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What is {partner} most proud of right now?', array['Work or studies','Our relationship','A personal goal','Friends and family']::text[]),
  ('de', 'Worauf ist {partner} gerade am meisten stolz?', array['Arbeit oder Studium','Unsere Beziehung','Ein persönliches Ziel','Freunde und Familie']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('best_gift', 'light-everyday', 2, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which gift would make {partner} happiest?', array['Something handmade','A shared experience','Something useful','A surprise note']::text[]),
  ('de', 'Über welches Geschenk würde sich {partner} am meisten freuen?', array['Etwas Selbstgemachtes','Ein gemeinsames Erlebnis','Etwas Nützliches','Ein überraschender Brief']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('place_to_live', 'light-everyday', 2, 'guess') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Where would {partner} like to live one day?', array['A big city','A small town','By the sea','In the countryside']::text[]),
  ('de', 'Wo würde {partner} eines Tages gern wohnen?', array['In einer Großstadt','In einer Kleinstadt','Am Meer','Auf dem Land']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('perfect_date', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What would be a perfect date night for us?', array['Cook together','Dinner out','Walk and talk','Games at home']::text[]),
  ('de', 'Was wäre ein perfektes Date für uns?', array['Zusammen kochen','Essen gehen','Spazieren und reden','Spiele zu Hause']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('superpower', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which little superpower would you pick?', array['Fly','Read minds','Stop time','Speak every language']::text[]),
  ('de', 'Welche kleine Superkraft würdest du wählen?', array['Fliegen','Gedanken lesen','Zeit anhalten','Jede Sprache sprechen']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('pet', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which pet would suit our home best?', array['A dog','A cat','Fish or birds','No pets']::text[]),
  ('de', 'Welches Haustier würde am besten zu uns passen?', array['Ein Hund','Eine Katze','Fische oder Vögel','Keine Haustiere']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('car_ride', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What should be playing on our next car ride?', array['Our playlist','The radio','A podcast','Silence']::text[]),
  ('de', 'Was soll auf unserer nächsten Autofahrt laufen?', array['Unsere Playlist','Das Radio','Ein Podcast','Stille']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('treat', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Pick a treat for today:', array['Ice cream','Chocolate','Fresh pastry','Fruit']::text[]),
  ('de', 'Such dir etwas Leckeres für heute aus:', array['Eis','Schokolade','Frisches Gebäck','Obst']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('next_trip', 'light-everyday', 1, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What kind of trip should we take next?', array['Beach holiday','City break','Hiking trip','Road trip']::text[]),
  ('de', 'Was für eine Reise sollen wir als Nächstes machen?', array['Strandurlaub','Städtetrip','Wanderreise','Roadtrip']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('feel_closest', 'light-everyday', 2, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'When do you feel closest to me?', array['When we talk late','When we laugh','When we are quiet together','When we help each other']::text[]),
  ('de', 'Wann fühlst du dich mir am nächsten?', array['Wenn wir spät noch reden','Wenn wir zusammen lachen','Wenn wir still zusammen sind','Wenn wir uns helfen']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('when_down', 'light-everyday', 2, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'When you are down, what helps you most?', array['Being listened to','A distraction','A plan','Some space']::text[]),
  ('de', 'Wenn es dir nicht gut geht, was hilft dir am meisten?', array['Zuhören','Ablenkung','Ein Plan','Etwas Freiraum']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('time_together', 'light-everyday', 2, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What matters most to you in our time together?', array['Fun','Calm','Adventure','Deep talks']::text[]),
  ('de', 'Was ist dir in unserer gemeinsamen Zeit am wichtigsten?', array['Spaß','Ruhe','Abenteuer','Tiefe Gespräche']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('five_years', 'light-everyday', 2, 'pick_one') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Five years from now, what do you want most?', array['A home of our own','Lots of travel','A growing family','Work we love']::text[]),
  ('de', 'Was wünschst du dir in fünf Jahren am meisten?', array['Ein eigenes Zuhause','Viel Reisen','Eine wachsende Familie','Arbeit, die wir lieben']::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('breakfast_for_dinner', 'light-everyday', 1, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Could you eat breakfast for dinner tonight?', null::text[]),
  ('de', 'Könntest du heute Abend Frühstück zum Abendessen essen?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('kitchen_dance', 'light-everyday', 1, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Would you dance with me in the kitchen right now?', null::text[]),
  ('de', 'Würdest du jetzt mit mir in der Küche tanzen?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('old_photos', 'light-everyday', 1, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you like looking at our old photos?', null::text[]),
  ('de', 'Schaust du dir gern unsere alten Fotos an?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('surprises', 'light-everyday', 1, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you enjoy surprises?', null::text[]),
  ('de', 'Magst du Überraschungen?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('say_sorry_first', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Is it easy for you to say sorry first?', null::text[]),
  ('de', 'Fällt es dir leicht, den ersten Schritt zur Entschuldigung zu machen?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('time_alone', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you sometimes need time alone, even when things are good?', null::text[]),
  ('de', 'Brauchst du manchmal Zeit für dich, auch wenn alles gut ist?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('ask_for_help', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you ask for help when you need it?', null::text[]),
  ('de', 'Bittest du um Hilfe, wenn du sie brauchst?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('try_something_new', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Would you try something new with me this month?', null::text[]),
  ('de', 'Würdest du diesen Monat etwas Neues mit mir ausprobieren?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('talk_about_future', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you like talking about our future?', null::text[]),
  ('de', 'Sprichst du gern über unsere Zukunft?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('feel_listened_to', 'light-everyday', 2, 'yes_no') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Do you feel listened to when we talk?', null::text[]),
  ('de', 'Fühlst du dich gehört, wenn wir reden?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('made_you_smile', 'light-everyday', 1, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What made you smile today?', null::text[]),
  ('de', 'Was hat dich heute zum Lächeln gebracht?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('our_song', 'light-everyday', 1, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which song reminds you of us, and why?', null::text[]),
  ('de', 'Welches Lied erinnert dich an uns, und warum?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('small_thing_appreciated', 'light-everyday', 2, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What is one small thing I did recently that you appreciated?', null::text[]),
  ('de', 'Was habe ich kürzlich Kleines getan, worüber du dich gefreut hast?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('relive_memory', 'light-everyday', 2, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Which memory of us would you like to relive?', null::text[]),
  ('de', 'Welche Erinnerung an uns würdest du gern noch einmal erleben?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('learned_about_self', 'light-everyday', 2, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What have you learned about yourself in this relationship?', null::text[]),
  ('de', 'Was hast du in dieser Beziehung über dich gelernt?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('untold_dream', 'deep-dreams', 3, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What is a dream you have not told many people about?', null::text[]),
  ('de', 'Von welchem Traum hast du bisher nur wenigen erzählt?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('most_grateful', 'deep-dreams', 3, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What are you most grateful for about us?', null::text[]),
  ('de', 'Wofür bist du bei uns am dankbarsten?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('need_more_of', 'deep-dreams', 3, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What do you need more of in your life right now?', null::text[]),
  ('de', 'Wovon brauchst du gerade mehr in deinem Leben?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('worry_to_share', 'deep-dreams', 3, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'What is a worry you would like to share with me?', null::text[]),
  ('de', 'Welche Sorge möchtest du gern mit mir teilen?', null::text[])) as v(locale, prompt, options);
with q as (insert into public.questions (key, category, depth, kind) values ('perfect_ordinary_day', 'deep-dreams', 3, 'write') returning id)
insert into public.question_texts (question_id, locale, prompt, options) select q.id, v.locale, v.prompt, v.options from q, (values
  ('en', 'Describe an ordinary, perfect day for us in ten years.', null::text[]),
  ('de', 'Beschreib einen ganz normalen, perfekten Tag für uns in zehn Jahren.', null::text[])) as v(locale, prompt, options);
