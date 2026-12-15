export function extractJsonText(raw) {
  let value = String(raw ?? '').trim()
    .replace(/^```json\s*/i, '')
    .replace(/^```\s*/, '')
    .replace(/\s*```$/, '')
    .trim();

  const objectStart = value.indexOf('{');
  const arrayStart = value.indexOf('[');
  const start = arrayStart >= 0 && (objectStart < 0 || arrayStart < objectStart)
    ? arrayStart
    : objectStart;
  if (start < 0) return '';

  const endChar = start === arrayStart ? ']' : '}';
  const end = value.lastIndexOf(endChar);
  if (end <= start) return '';

  return value.slice(start, end + 1);
}

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    // CORS preflight
    if (request.method === 'OPTIONS') {
      return new Response(null, {
        headers: {
          'access-control-allow-origin': '*',
          'access-control-allow-methods': 'GET,POST,DELETE,OPTIONS',
          'access-control-allow-headers': 'content-type,x-admin-token',
        },
      });
    }

    // PUBLIC: list all updates
    if (url.pathname === '/updates' && request.method === 'GET') {
      const list = await env.UPDATES_KV.get('all_updates');
      const updates = list ? JSON.parse(list) : [];
      return new Response(JSON.stringify(updates), {
        headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
      });
    }

    // ADMIN: post a new update
    if (url.pathname === '/updates' && request.method === 'POST') {
      const token = request.headers.get('x-admin-token');
      if (token !== env.ADMIN_TOKEN) {
        return new Response(JSON.stringify({ error: 'Unauthorized' }), {
          status: 401,
          headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
        });
      }
      let body;
      try {
        body = await request.json();
      } catch (e) {
        return new Response(JSON.stringify({ error: 'Invalid JSON body' }), {
          status: 400,
          headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
        });
      }
      const { title, description, version } = body;
      if (!title || !description) {
        return new Response(JSON.stringify({ error: 'Missing title or description' }), {
          status: 400,
          headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
        });
      }
      const existingRaw = await env.UPDATES_KV.get('all_updates');
      const updates = existingRaw ? JSON.parse(existingRaw) : [];
      updates.unshift({
        title,
        description,
        version: version || '',
        date: new Date().toISOString().slice(0, 10),
      });
      const trimmed = updates.slice(0, 30);
      await env.UPDATES_KV.put('all_updates', JSON.stringify(trimmed));
      return new Response(JSON.stringify({ success: true }), {
        headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
      });
    }

    // ADMIN: delete an update by index
    if (url.pathname === '/updates' && request.method === 'DELETE') {
      const token = request.headers.get('x-admin-token');
      if (token !== env.ADMIN_TOKEN) {
        return new Response(JSON.stringify({ error: 'Unauthorized' }), {
          status: 401,
          headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
        });
      }
      let body;
      try {
        body = await request.json();
      } catch (e) {
        return new Response(JSON.stringify({ error: 'Invalid JSON body' }), { status: 400 });
      }
      const existingRaw = await env.UPDATES_KV.get('all_updates');
      const updates = existingRaw ? JSON.parse(existingRaw) : [];
      updates.splice(body.index, 1);
      await env.UPDATES_KV.put('all_updates', JSON.stringify(updates));
      return new Response(JSON.stringify({ success: true }), {
        headers: { 'content-type': 'application/json', 'access-control-allow-origin': '*' },
      });
    }


    if (url.pathname !== '/command' || request.method !== 'POST') {
      return new Response('Not Found', { status: 404 });
    }

    let body;
    try {
      body = await request.json();
    } catch (e) {
      return new Response(JSON.stringify({ error: 'Invalid JSON body' }), {
        status: 400,
        headers: { 'content-type': 'application/json' },
      });
    }

    const { speech, deviceId } = body;

    if (!speech || typeof speech !== 'string') {
      return new Response(JSON.stringify({ error: 'Missing "speech" field' }), {
        status: 400,
        headers: { 'content-type': 'application/json' },
      });
    }

    if (!deviceId || typeof deviceId !== 'string') {
      return new Response(JSON.stringify({ error: 'Missing "deviceId" field' }), {
        status: 400,
        headers: { 'content-type': 'application/json' },
      });
    }

    // Do not consume a device's quota when the Worker has no provider key.
    if (!env.GROQ_API_KEY) {
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Cloud command parsing is not configured.' }),
        { status: 503, headers: { 'content-type': 'application/json' } }
      );
    }

    // --- Rate limiting: max 50 requests per device per day ---
    const today = new Date().toISOString().slice(0, 10); // YYYY-MM-DD
    const rateLimitKey = `ratelimit:${deviceId}:${today}`;
    const DAILY_LIMIT = 50;

    const currentCountRaw = await env.RATE_LIMIT_KV.get(rateLimitKey);
    const currentCount = currentCountRaw ? parseInt(currentCountRaw, 10) : 0;

    if (currentCount >= DAILY_LIMIT) {
      return new Response(
        JSON.stringify({
          action: 'reply',
          message: 'Daily request limit reached. Try again tomorrow.',
        }),
        { status: 429, headers: { 'content-type': 'application/json' } }
      );
    }

    // Increment count, expire after 26 hours (safety buffer past midnight)
    await env.RATE_LIMIT_KV.put(rateLimitKey, String(currentCount + 1), {
      expirationTtl: 60 * 60 * 26,
    });

    // --- Call Groq's OpenAI-compatible chat-completions API ---
    const systemPrompt = `
You are the cloud command parser for J.A.R.V.I.S., an Android voice assistant.
Return ONLY one JSON object. Do not add prose or markdown fences.

Schema:
{
  "action": "open_app | close_app | call | send_sms | toggle_setting | set_volume | media_control | play_media | set_alarm | set_timer | open_clock | open_vision | web_search | read_screen | screenshot | lock_app | unlock_app | set_pin | whatsapp_message | whatsapp_call | telegram_message | share_file | set_reminder | read_clipboard | notif_summary | search_sms | search_photos | search_mail | create_event | calendar_next | focus_mode | open_url | now_playing | remember | recall | briefing | multi_step | reply",
  "target": "string or null - app/contact/setting/value/time/duration/query",
  "message": "string or null - SMS body, reminder text, or spoken answer",
  "extra": {"key": "value"},
  "steps": []
}

Rules:
- Understand English, Hindi (Devanagari), and Hinglish equally well.
- Common Hinglish/Hindi verbs: kholo/khol do = open; band karo = close/off; call karo = call; message bhejo = send_sms; bajao/chalao = play_media; lagao/set karo = set alarm/timer/reminder; volume badhao/kam karo = volume up/down; torch/flashlight chalu karo = flashlight; wifi/bluetooth band karo = toggle setting; screen padho = read_screen; photo dhoondo = search_photos; yaad rakho = remember; yaad hai = recall.
- If the user asks to DO something on the phone, return the device action. Never use "reply" to refuse a device action.
- If it is a normal question or conversation, use "reply" and put a short answer in "message". Match the user's language and address English users as "sir".
- Hindi usually places the verb last: "whatsapp kholo" -> open_app/"WhatsApp"; "pita ji ko call karo" -> call/"Pita ji"; "5 minute ka timer laga do" -> set_timer/"300".
- Keep spoken contact names exactly as heard ("pita ji", "mummy", "Rahul").
- For open_app, target is the common app name. For send_sms, target is the contact and message is the body. For call, target is the contact.
- For toggle_setting, target is one of wifi, bluetooth, flashlight, airplane_mode.
- For set_volume, target is up, down, mute, max, or a 0–100 number.
- For set_alarm, target is HH:mm. For set_timer, target is total seconds. For set_reminder, target is minutes from now and message is the reminder text.
- For multiple actions ("then", "and then", "phir", "uske baad"), return action "multi_step" and put the ordered actions in "steps".
- Never include commentary outside the JSON object.
`.trim();

    const groqUrl = 'https://api.groq.com/openai/v1/chat/completions';
    const groqBody = {
      model: env.GROQ_MODEL || 'openai/gpt-oss-20b',
      messages: [
        { role: 'system', content: systemPrompt },
        { role: 'user', content: speech },
      ],
      temperature: 0.1,
      max_tokens: 700,
      response_format: { type: 'json_object' },
    };

    let groqResponse;
    try {
      groqResponse = await fetch(groqUrl, {
        method: 'POST',
        headers: {
          'content-type': 'application/json',
          authorization: `Bearer ${env.GROQ_API_KEY}`,
        },
        body: JSON.stringify(groqBody),
      });
    } catch (e) {
      console.error('Groq request failed', e instanceof Error ? e.message : String(e));
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Network error contacting AI service.' }),
        { status: 502, headers: { 'content-type': 'application/json' } }
      );
    }

    if (!groqResponse.ok) {
      // Do not expose provider payloads to clients; they may contain account details.
      console.error(`Groq API error: HTTP ${groqResponse.status}`);
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Cloud command parsing is unavailable right now.' }),
        { status: 502, headers: { 'content-type': 'application/json' } }
      );
    }

    let groqData;
    try {
      groqData = await groqResponse.json();
    } catch (e) {
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Could not parse AI response.' }),
        { status: 502, headers: { 'content-type': 'application/json' } }
      );
    }

    const text = extractJsonText(groqData?.choices?.[0]?.message?.content);
    if (!text) {
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Could not parse AI response.' }),
        { status: 502, headers: { 'content-type': 'application/json' } }
      );
    }

    // Validate it's actually JSON before sending back.
    try {
      JSON.parse(text);
    } catch (e) {
      return new Response(
        JSON.stringify({ action: 'reply', message: 'Sorry, I could not understand that.' }),
        { status: 200, headers: { 'content-type': 'application/json' } }
      );
    }

    return new Response(text, {
      status: 200,
      headers: { 'content-type': 'application/json' },
    });
  },
};
