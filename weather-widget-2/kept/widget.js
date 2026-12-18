const M = Modifier, P = ColorProvider, { Normal, Medium, SemiBold, Bold } = FontWeight, middle = Alignment.CenterVertically;
const K = { ground: P("#2046B4", "#132D77"), ink: P("#FFFFFF", "#FFFFFF"), soft: P("#CED6EF", "#BDC5D9"), muted: P("#C7D1EC", "#A5AFCB"), box: P("#173796", "#0B1F5B"), accent: P("#F6DA6F", "#F6DA6F"), onAccent: P("#132D77", "#132D77"), track: P("#4665C1", "#495D96"), mate: P("#FFBFDC", "#FFBFDC"), onMate: P("#132D77", "#132D77"), sun: P("#F6DA6F", "#F6DA6F"), moon: P("#FFF1C7", "#EDE3C2"), cloud: P("#FFFFFF", "#DCE5EE") };
// The place: the widget cannot read the phone's location, so it is set here.
const HERE = { lat: 36.2001, lon: -86.5186, name: "Mt. Juliet" };
// 5 forecast models, averaged: NOAA GFS/HRRR, ECMWF (European), Canada GEM, Germany ICON, UK Met Office.
// Plus the National Weather Service's own forecast (Nashville office), and its alerts.
const MODELS = ["gfs_seamless", "ecmwf_ifs025", "gem_seamless", "icon_seamless", "ukmo_seamless"];
const NWS_FORECAST = "https://api.weather.gov/gridpoints/OHX/59,59/forecast";
const NWS_PAGE = "https://forecast.weather.gov/MapClick.php?lat=36.2001&lon=-86.5186", RADAR_PAGE = "https://radar.weather.gov/station/KOHX/standard";
const radarUrl = t => "https://mesonet.agron.iastate.edu/GIS/radmap.php?layers%5B%5D=nexrad&layers%5B%5D=uscounties&layers%5B%5D=interstates&layers%5B%5D=sbw&bbox=-87.62,35.30,-85.42,37.10&width=480&height=480&t=" + t;

const edge = ctx => (ctx.width < 150 || ctx.height < 130 ? 16 : 20);
const say = (text, size, weight, color, m = M, more) => Text(String(text), m, { fontSize: size, fontWeight: weight, color, letterSpacing: 0, maxLines: 1, overflow: TextOverflow.Ellipsis, ...(more?.maxLines > 1 && size < 20 ? { lineHeight: size * 1.3 } : {}), ...more });
const label = (K, text, icon, m = M) => Row(m, { verticalAlignment: Alignment.CenterVertically, horizontalArrangement: Arrangement.spacedBy(6) }, icon ? Icon(icon, M.size(20), { tint: K.ink }) : null, say(text, 15, FontWeight.Normal, K.soft));
const heroSize = (value, room, most = 34) => [48, 34, 28].find(s => s <= most && [...String(value)].reduce((w, c) => w + (/[a-z .,:]/.test(c) ? 0.52 : c > '\u2E7F' ? 1 : 0.6), 0) * s <= room * 0.92) ?? 20;
const hero = (K, value, room, m = M, most = 34) => say(value, heroSize(value, room, most), FontWeight.Bold, K.ink, m, { maxLines: 2 });
const well = (K, m, pad, ...kids) => Column(m.background(K.box, RoundedCornerShape(16)).padding({ horizontal: pad, vertical: 12 }), ...kids);
const fits = (room, pitch, ctx) => Math.max(1, Math.floor(room / (pitch * Math.min(ctx.fontScale, 1.2)) + (ctx.fontScale > 1 ? 0.15 : 0)));
const paint = (d, parts) => parts.flat(20).forEach(part => part && part(d));
const oval = (x, y, w, h, color, more) => d => d.drawOval({ color, topLeft: Offset(x, y), size: Size(w, h), ...more });
const cloud = (x, y, w, color) => { const r = (left, top, wide, high = wide) => Rect(x + w * left, y + w * top, x + w * (left + wide), y + w * (top + high)); return d => d.drawPath({ color, path: Path().addRect(r(0.15, 0.2, 0.7, 0.3)).addOval(r(0, 0.2, 0.3)).addOval(r(0.7, 0.2, 0.3)).addOval(r(0.16, 0, 0.42)).addOval(r(0.48, 0.08, 0.32)) }); };
const line = (width = 2, dash, cap = StrokeCap.Round) => ({ style: Stroke({ width, cap, ...(dash ? { pathEffect: PathEffect.dashPathEffect(dash) } : {}) }) });
const SKY_GLYPHS = { low: "M5 17.4C3.3 17.4 2 16.1 2 14.4C2 12.9 3.1 11.6 4.6 11.4C5.3 9.6 7 8.4 9 8.4C11.4 8.4 13.3 10.1 13.7 12.4C14.9 12.7 15.8 13.7 15.8 14.9C15.8 16.3 14.7 17.4 13.3 17.4Z", mid: "M5.6 15.6C3.7 15.6 2.2 14.1 2.2 12.2C2.2 10.5 3.5 9 5.2 8.8C6 6.4 7.9 4.6 10.2 4.6C12.9 4.6 15.1 6.8 15.5 9.6C16.9 9.9 17.8 11.2 17.8 12.6C17.8 14.3 16.6 15.6 15 15.6Z", high: "M5.6 12.4C3.7 12.4 2.2 10.9 2.2 9C2.2 7.3 3.5 5.8 5.2 5.6C6 3.6 7.9 2.2 10.2 2.2C12.9 2.2 15.1 4.2 15.5 6.8C16.9 7.1 17.8 8.2 17.8 9.6C17.8 11.2 16.6 12.4 15 12.4Z",
  sun: "M9.4 6.8C9.9 5.2 11.4 4.2 13 4.2C15.1 4.2 16.8 5.9 16.8 8C16.8 9.1 16.3 10.1 15.6 10.8C15.3 10.7 15.1 10.6 14.9 10.6C14 8.4 11.9 6.9 9.4 6.8Z", rays: "M13 1L13 2.2M17.9 3.1L17.1 3.9M20 8L18.8 8M8.1 3.1L8.9 3.9", moon: "M10.4 6.9C10.5 4.6 11.9 2.7 13.9 2C13.5 4.9 15.6 7.6 18.6 7.7C18.1 9.3 16.9 10.5 15.4 11C15.2 10.9 15.1 10.8 14.9 10.7C14.1 8.7 12.4 7.3 10.4 6.9Z",
  rain: "M6.4 14.6L5.4 17.8M10.4 14.6L9.4 17.8M14.4 14.6L13.4 17.8", drizzle: "M6 14.8L5.7 15.8M10 16.6L9.7 17.6M14 14.8L13.7 15.8", snow: "M6 15.2L6 15.3M10 15.2L10 15.3M14 15.2L14 15.3M8 17.8L8 17.9M12 17.8L12 17.9", fog: "M4 14.9L14 14.9M6 17.6L16 17.6", storm: "M10.8 13.2L7.6 16.6L9.8 16.6L9 19.4L12.6 15.6L10.2 15.6Z" };
const skyGlyph = (kind, s, cloud, sun, wet = cloud, night = false) => kind === "clear" ? Icon(night ? "moonFilled" : "sunFilled", M.size(s), { tint: sun, contentDescription: kind }) : Canvas(M.size(s).semantics({ contentDescription: kind }), { viewport: [20, 20] }, d => {
  const fill = (k, color) => d.drawPath({ path: Path(SKY_GLYPHS[k]), color }), rule = (k, color, w = 13) => d.drawPath({ path: Path(SKY_GLYPHS[k]), color, ...line(s / w) });
  if (kind === "partly") { fill("low", cloud); fill(night ? "moon" : "sun", sun); if (!night) rule("rays", sun, 16); } else if (kind === "cloud") fill("mid", cloud); else { fill("high", cloud); if (kind === "storm") fill(kind, sun); else rule(kind, kind === "rain" || kind === "drizzle" ? wet : cloud, kind === "snow" ? 11 : 13); } });

const white = c => (c >= 71 && c <= 77) || c === 85 || c === 86;
const word = c => (c === 0 ? "Clear" : c === 1 ? "Mostly clear" : c === 2 ? "Partly cloudy" : c === 3 ? "Overcast" : c <= 48 ? "Fog" : [56, 57, 66, 67].includes(c) ? "Freezing rain" : c <= 57 ? "Drizzle" : c <= 67 ? "Rain" : c <= 77 ? "Snow" : c <= 82 ? "Showers" : c <= 86 ? "Snow showers" : "Thunderstorm");
const skyOf = (c, day, lit) => skyGlyph(c === 0 ? "clear" : c <= 2 ? "partly" : c === 3 ? "cloud" : c <= 48 ? "fog" : c <= 57 ? "drizzle" : white(c) ? "snow" : c >= 95 ? "storm" : "rain", 20, lit ? K.accent : K.soft, lit ? K.accent : K.soft, lit ? K.accent : K.soft, !day);
const isF = ctx => (ctx.state.unit ?? ctx.units.temperature) === "fahrenheit";
// Consensus of the sources: the mean of each number, the most common sky (a tie goes to the wetter one).
const valuesOf = (block, name, i) => MODELS.map(m => block[name + "_" + m]).concat([block[name]]).filter(a => a != null).map(a => (i == null ? a : a[i])).filter(x => typeof x === "number");
const mean = v => (v.length ? v.reduce((a, b) => a + b, 0) / v.length : null);
const modeOf = v => (v.length ? [...v].sort((a, b) => v.filter(x => x === b).length - v.filter(x => x === a).length || b - a)[0] : 2);
const RANK = { Extreme: 0, Severe: 1, Moderate: 2, Minor: 3 };
const NWS_HEAD = { headers: { Accept: "application/geo+json", "User-Agent": "HomeScreenWidget/1.0 (Android)" } };
const nextDate = s => new Date(Date.parse(s + "T12:00:00Z") + 86400000).toISOString().slice(0, 10);
const tens = r => Math.round(r / 10) * 10;
// The parts of a line that fit its room, at about 0.55 x the font size a letter.
const fitLine = (parts, room, size = 15) => parts.filter(Boolean).reduce((s, p) => (!s ? p : (s + " · " + p).length * size * 0.56 <= room ? s + " · " + p : s), "");

widget = {
  initialState: { w: null, alerts: [], radarT: 0, unit: null, view: "days" },
  refreshMinutes: 15,
  leftOut: { small: ["refresh", "view"], wide: ["view"] },
  actions: { async refresh(ctx) { await widget.load(ctx); }, unit(ctx) { ctx.state.unit = isF(ctx) ? "celsius" : "fahrenheit"; }, view(ctx, a) { ctx.state.view = a?.to === "hours" ? "hours" : "days"; } },
  async load(ctx) {
    const r = await fetch("https://api.open-meteo.com/v1/forecast?latitude=" + HERE.lat + "&longitude=" + HERE.lon
      + "&current=temperature_2m,apparent_temperature,weather_code,is_day&hourly=temperature_2m,apparent_temperature,weather_code,precipitation_probability,is_day"
      + "&daily=temperature_2m_max,temperature_2m_min,weather_code,precipitation_probability_max,sunrise,sunset"
      + "&models=" + MODELS.join(",") + "&forecast_days=8&timezone=auto&timeformat=unixtime");   // Celsius
    if (!r.ok) throw new Error("HTTP " + r.status);
    const d = await r.json();
    if (!d.hourly?.time || !d.daily?.time) throw new Error("bad shape");
    // The Weather Service's own forecast: the high of each day, the low of the night before it, the chance of rain. A failure here leaves it out.
    const nws = {};
    try {
      const n = await fetch(NWS_FORECAST, NWS_HEAD);
      if (n.ok) for (const p of (await n.json())?.properties?.periods ?? []) {
        if (typeof p?.temperature !== "number" || typeof p.startTime !== "string") continue;
        const c = p.temperatureUnit === "F" ? (p.temperature - 32) / 1.8 : p.temperature, date = p.isDaytime ? p.startTime.slice(0, 10) : nextDate(p.startTime.slice(0, 10));
        const e = (nws[date] ??= {}); if (p.isDaytime) { e.hi = c; e.rain = p.probabilityOfPrecipitation?.value ?? null; } else e.lo = c;
      }
    } catch (e) {}
    const off = (d.utc_offset_seconds ?? 0) * 1000, c = d.current ?? {}, temp = mean(valuesOf(c, "temperature_2m")), last = d.hourly.time.length - 1;
    // The chance of rain is given for the hour BEFORE each time: the hour that starts at [i] reads it at [i + 1].
    const hours = d.hourly.time.map((t, i) => ({ at: t * 1000, temp: mean(valuesOf(d.hourly, "temperature_2m", i)), feels: mean(valuesOf(d.hourly, "apparent_temperature", i)), code: modeOf(valuesOf(d.hourly, "weather_code", i)),
      rain: mean(valuesOf(d.hourly, "precipitation_probability", Math.min(i + 1, last))), day: mean(valuesOf(d.hourly, "is_day", i)) >= 0.5 }))
      .filter(h => h.temp != null && h.at >= ctx.now - 3600000).slice(0, 30);
    const days = d.daily.time.map((t, i) => { const x = nws[new Date(t * 1000 + off).toISOString().slice(0, 10)] ?? {};
      const hi = valuesOf(d.daily, "temperature_2m_max", i).concat(x.hi ?? []), lo = valuesOf(d.daily, "temperature_2m_min", i).concat(x.lo ?? []), rain = valuesOf(d.daily, "precipitation_probability_max", i).concat(x.rain ?? []);
      return { at: t * 1000, hi: mean(hi), lo: mean(lo), code: modeOf(valuesOf(d.daily, "weather_code", i)), rain: mean(rain), rise: mean(valuesOf(d.daily, "sunrise", i)) * 1000, set: mean(valuesOf(d.daily, "sunset", i)) * 1000 }; })
      .filter(x => x.hi != null && x.lo != null);
    const used = MODELS.filter(m => (d.daily["temperature_2m_max_" + m] ?? []).some(x => x != null)).length + (Object.keys(nws).length ? 1 : 0);
    ctx.state.w = { zone: d.timezone, at: ctx.now, temp: temp ?? hours[0]?.temp, feels: mean(valuesOf(c, "apparent_temperature")), code: modeOf(valuesOf(c, "weather_code")), hours, days, used: used || 1 };
    ctx.state.radarT = Math.floor(ctx.now / 300000);
    try {   // National Weather Service alerts: tornado, severe storm, flood. A failure here keeps the last list.
      const a = await fetch("https://api.weather.gov/alerts/active?point=" + HERE.lat + "," + HERE.lon, NWS_HEAD);
      if (a.ok) { const j = await a.json(); ctx.state.alerts = (j.features ?? []).map(f => f?.properties).filter(p => p?.event && p.status !== "Test")
        .map(p => ({ id: String(p.id ?? p.event), event: String(p.event).slice(0, 60), sev: RANK[p.severity] ?? 4, ends: Date.parse(p.ends ?? p.expires ?? "") || null }))
        .sort((x, y) => (/tornado/i.test(y.event) - /tornado/i.test(x.event)) || x.sev - y.sev).slice(0, 6); }
    } catch (e) {}
  },
  timeline(ctx) { const next = Math.ceil((ctx.now + 1000) / 3600000) * 3600000; return Array.from({ length: 6 }, (_, i) => ({ at: next + i * 3600000, state: {} })); },
  render(ctx) {
    const W = ctx.width, H = ctx.height, f = ctx.size, w = ctx.state.w, E = edge(ctx), fs = ctx.fontScale, F = isF(ctx);
    const deg = c => (c == null ? "–" : Math.round(F ? c * 1.8 + 32 : c) + "°");
    const key = f === "small" ? null : IconButton(M.size(20).requiredSize(32), { onClick: action("refresh") }, Icon("arrowClockwise", M.size(20), { bold: true, tint: K.accent, contentDescription: "Refresh" }));
    const head = Row(M.fillMaxWidth().height(32), { verticalAlignment: middle }, label(K, HERE.name + (w && f === "large" && W >= 330 ? " · " + w.used + " sources" : ""), null, M.weight(1)), key);
    const root = (...kids) => MaterialTheme({ colorScheme: { primary: K.accent, onPrimary: K.onAccent } }, Surface({ color: K.ground, contentColor: K.ink }, Column(M.fillMaxSize().padding(E), head, kids)));
    if (!w) return root(Spacer(M.height(6)), say(ctx.loadError ? "No forecast yet" : "One moment", 20, Bold, K.ink, M, { maxLines: 2 }), Spacer(M.weight(1)));
    const at = w.hours.filter(h => h.at <= ctx.now).pop() ?? w.hours[0], fresh = at && ctx.now - at.at < 3600000;
    const code = fresh ? at.code : w.code, temp = fresh ? at.temp : w.temp, feels = fresh && at.feels != null ? at.feels : w.feels;
    const today = w.days.filter(x => x.at <= ctx.now).pop() ?? w.days[0], day = today ? ctx.now >= today.rise && ctx.now < today.set : true;
    // Next 24 hours: the high and the low, with their hours.
    const next24 = w.hours.filter(h => h.at > ctx.now - 3600000 && h.at <= ctx.now + 86400000);
    const hiH = next24.reduce((a, b) => (b.temp > a.temp ? b : a), next24[0] ?? at), loH = next24.reduce((a, b) => (b.temp < a.temp ? b : a), next24[0] ?? at);
    const h12 = ctx.units.hours === 12, hour = ms => new Intl.DateTimeFormat(ctx.locale, { ...(h12 ? { hour: "numeric", hour12: true } : { hour: "2-digit", minute: "2-digit", hourCycle: "h23" }), timeZone: w.zone }).format(new Date(ms)).replace(/\s/g, "");
    const hilo = "H " + deg(hiH?.temp) + "  L " + deg(loH?.temp), hiloLong = "Next 24h: high " + deg(hiH?.temp) + " at " + hour(hiH.at) + ", low " + deg(loH?.temp) + " at " + hour(loH.at);
    const line15 = (t, m = M) => say(t, 15, Normal, K.soft, m);
    // The sky: 1 flat sun or moon, a cloud, drops or flakes.
    const skyAt = R => Canvas(M.size(R, R).semantics({ contentDescription: word(code) }), d => paint(d, [code >= 51 ? [cloud(0, R * 0.08, R, K.cloud), [0.25, 0.5, 0.75].map((x, i) => white(code) ? oval(R * x - 3, R * (0.66 + (i % 2) * 0.12), 6, 6, K.accent) : oval(R * x - 2, R * (0.64 + (i % 2) * 0.1), 4, R * 0.2, K.accent))]
      : code >= 3 ? cloud(0, R * 0.2, R, K.cloud) : [oval(code >= 2 ? R * 0.3 : R * 0.1, R * 0.1, R * 0.8, R * 0.8, day ? K.sun : K.moon), code >= 2 ? cloud(0, R * 0.42, R * 0.8, K.cloud) : null]]));
    const now = deg(temp) + (F ? "F" : "C"), unit = (m, ...kids) => Row(m.heightIn({ min: 40 }).clickable(action("unit")).semantics({ contentDescription: "Show in " + (F ? "Celsius" : "Fahrenheit") }), { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(8) }, kids);
    // The hero with the sky at its end; with little room the sky goes, the number stays whole.
    const heroRow = (room, m = M.fillMaxWidth()) => { const R = f === "large" && room >= 200 ? 56 : 44, sky = room - R - 8 >= 96 * fs;
      return Row(m, { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(8) }, unit(M.weight(1), hero(K, now, sky ? room - R - 8 : room)), sky ? skyAt(R) : null); };
    const rainNow = next24.slice(0, 3).reduce((a, h) => Math.max(a, h.rain ?? 0), 0), feelsWord = feels == null ? null : "feels " + deg(feels);
    // Where the sky word and "feels" do not both fit, "feels" stays: the sky picture shows the sky.
    const meta = room => { const both = fitLine([word(code), feelsWord], room / fs), rain = rainNow >= 20 ? "rain " + tens(rainNow) + "%" : null;
      return !feelsWord || both.includes("feels") ? fitLine([both, rain], room / fs) : fitLine(["Feels " + deg(feels), rain], room / fs); };
    // Alerts from the weather service, in the slot of the line that they replace: the same height either way.
    const alerts = (ctx.state.alerts ?? []).filter(a => !a.ends || a.ends > ctx.now);
    const slot = (m, other) => Box(m.fillMaxWidth().height(44 * Math.min(fs, 1.3)), { contentAlignment: Alignment.CenterStart }, alerts.length
      ? Row(M.fillMaxSize().clip(RoundedCornerShape(12)).background(K.mate).clickable(openUrl(NWS_PAGE)).padding({ horizontal: 8 }), { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(6) },
        Icon("warning", M.size(20), { tint: K.onMate, bold: true }), say(alerts[0].event + (alerts.length > 1 ? " +" + (alerts.length - 1) : ""), 13, SemiBold, K.onMate, M.weight(1), { maxLines: 2 }))
      : other);
    // Radar of the area, from the weather service's stations, with the place as a dot in the middle.
    const radar = s => Box(M.size(s).clip(RoundedCornerShape(16)).background(K.box).clickable(openUrl(RADAR_PAGE)), { contentAlignment: Alignment.Center },
      Image(radarUrl(ctx.state.radarT), M.size(s), { contentScale: ContentScale.Crop, contentDescription: "Radar map around " + HERE.name }),
      Box(M.size(12).background(K.accent, CircleShape).border(2, K.onAccent, CircleShape)),
      Box(M.align(Alignment.BottomStart).padding(6).background(K.ground, RoundedCornerShape(8)).padding({ horizontal: 6, vertical: 2 }), say("Radar", 13, SemiBold, K.ink)));
    const narrow = W < 240, z = narrow ? 13 : 15, gap = W < 160 ? 4 : narrow ? 6 : 8;
    const num = (t, c, m = M) => say(t, z, c === K.soft ? Normal : SemiBold, c, m, { textAlign: TextAlign.End, fontFeatureSettings: "tnum" });
    const dayName = (x, lit) => (lit && !narrow ? "Today" : new Intl.DateTimeFormat(ctx.locale, { weekday: "short", timeZone: w.zone }).format(new Date(x.at + 43200000)));
    const days = w.days.filter(x => x.at >= (today?.at ?? 0)).slice(0, 7), low = Math.min(...days.map(x => x.lo)), span = Math.max(1, Math.max(...days.map(x => x.hi)) - low);
    const dayRow = (x, lit) => { const ink = lit ? K.accent : K.ink;
      if (narrow) return [say(dayName(x, lit), z, lit ? SemiBold : Normal, ink, M.weight(1)), W < 200 ? null : skyOf(x.code, true, lit), num(deg(x.hi), ink), num(deg(x.lo), K.soft)];
      return [say(dayName(x, lit), z, lit ? SemiBold : Normal, ink, M.width(52 * fs)), skyOf(x.code, true, lit),
        W >= 300 ? say(x.rain >= 20 ? tens(x.rain) + "%" : "", 13, Normal, K.soft, M.width(38 * fs), { textAlign: TextAlign.End, fontFeatureSettings: "tnum" }) : null,
        num(deg(x.lo), K.soft, M.width(36 * fs)), Row(M.weight(1).height(8).background(K.track, CircleShape), Spacer(M.weight(x.lo - low + 0.01)), Box(M.weight(Math.max(0.5, x.hi - x.lo)).fillMaxHeight().background(lit ? K.accent : K.soft, CircleShape)), Spacer(M.weight(low + span - x.hi + 0.01))),
        num(deg(x.hi), ink, M.width(36 * fs))]; };
    // Hour by hour: the chance of rain as a number and a bar, then the temperature.
    const hours = w.hours.filter(h => h.at > ctx.now - 3600000).slice(0, 24);
    const hourRow = (h, lit) => { const ink = lit ? K.accent : K.ink, r = h.rain == null ? null : tens(h.rain), pct = num(r == null ? "–" : r + "%", r >= 30 ? K.ink : K.soft, M.width((narrow ? 34 : 40) * fs));
      const tight = W / fs < 150, name = say(lit ? "Now" : tight ? hour(h.at).replace(/([AP])M$/i, (_, a) => a.toLowerCase()) : hour(h.at), z, lit ? SemiBold : Normal, ink, narrow ? M.weight(1) : M.width(52 * fs));
      if (narrow) return [name, W / fs < 200 ? null : skyOf(h.code, h.day, lit), tight ? num(r == null ? "–" : r + "%", r >= 30 ? K.ink : K.soft) : pct, W / fs < 170 ? null : num(deg(h.temp), ink, M.width(34 * fs))];
      return [name, skyOf(h.code, h.day, lit), Box(M.weight(1).height(8).clip(CircleShape).background(K.track), Box(M.fillMaxHeight().fillMaxWidth(Math.max(0.03, (r ?? 0) / 100)).background(lit ? K.accent : K.soft))),
        pct, num(deg(h.temp), ink, M.width(36 * fs))]; };
    const view = ctx.state.view === "hours" ? "hours" : "days";
    const tab = (id, text, m = M) => { const on = view === id;
      return Box(m.heightIn({ min: 32 }).clip(CircleShape).background(on ? K.accent : K.track).clickable(action("view", { to: id })).semantics({ contentDescription: text + (on ? ", shown" : "") }).padding({ horizontal: 12 }),
        { contentAlignment: Alignment.Center }, say(text, 13, on ? SemiBold : Normal, on ? K.onAccent : K.ink)); };
    // Narrow: 1 key that turns to the other list. Else 2 tabs.
    const tabs = narrow ? tab(view === "hours" ? "days" : "hours", W < 170 ? (view === "hours" ? "7 days" : "Hourly") : view === "hours" ? "See 7 days" : "See hourly", M.fillMaxWidth())
      : Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(6) }, tab("days", "7 days"), tab("hours", "Hourly"));
    const list = room => { const all = view === "hours" ? hours : days, k = Math.min(all.length, fits(room - 40, 36, ctx));
      return well(K, M.fillMaxWidth().weight(1), W < 160 ? 8 : narrow ? 10 : 14, tabs, Spacer(M.height(8)),
        LazyColumn(M.weight(1), items(all, { key: x => x.at }, x => Row(M.fillMaxWidth().fillParentMaxHeight(1 / k), { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(gap) }, view === "hours" ? hourRow(x, x === all[0]) : dayRow(x, x === all[0]))))); };
    if (f === "small") { const R = W < 160 || H < 180 ? 40 : 48, t = W < 160 ? 13 : 15;
      return root(Row(M.fillMaxWidth(), { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(8) }, unit(M.weight(1), hero(K, now, W - 2 * E - R - 8)), skyAt(R)), Spacer(M.weight(1)),
        slot(M, Column({ verticalArrangement: Arrangement.spacedBy(4) }, say(feels == null ? word(code) : "Feels " + deg(feels), t, Normal, K.soft), say(deg(hiH?.temp) + " / " + deg(loH?.temp) + (W >= 170 ? " next 24h" : ""), t, Normal, K.soft, M, { fontFeatureSettings: "tnum" })))); }
    if (f === "wide" && H < 160) return Surface({ color: K.ground, contentColor: K.ink }, Row(M.fillMaxSize().padding({ horizontal: E, vertical: 8 }), { verticalAlignment: middle, horizontalArrangement: Arrangement.spacedBy(12) },
      unit(M, hero(K, now, W / 4), skyAt(40)), Column(M.weight(1), { verticalArrangement: Arrangement.spacedBy(4) }, alerts.length ? slot(M, null) : [say(HERE.name, 13, Normal, K.soft), say(fitLine([word(code), feelsWord], W - W / 4 - 120, 13), 13, Normal, K.soft), say(hilo, 13, Normal, K.soft)]), key));
    if (f === "wide") { const S = Math.min(H - 2 * E, W * 0.42), room = W - S - 2 * E - 12;
      return MaterialTheme({ colorScheme: { primary: K.accent, onPrimary: K.onAccent } }, Surface({ color: K.ground, contentColor: K.ink }, Row(M.fillMaxSize().padding(E), { horizontalArrangement: Arrangement.spacedBy(12) },
        Column(M.weight(1).fillMaxHeight(), head, heroRow(room), H >= 200 ? line15(meta(room)) : null, Spacer(M.weight(1)), slot(M, line15(H < 200 ? fitLine([hilo, feelsWord], room / fs) : hilo))), radar(S)))); }
    if (f === "tall") { const S = H >= 600 ? Math.min(W - 2 * E, H * 0.28) : 0, low = H < 340;
      return root(heroRow(W - 2 * E), low ? null : line15(meta(W - 2 * E)), slot(M, line15(low ? fitLine([feelsWord, hilo], (W - 2 * E) / fs) : hilo)), S ? Spacer(M.height(8)) : null, S ? Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.Center }, radar(S)) : null, Spacer(M.height(12)),
        list(H - 2 * E - 32 - 40 * fs - (low ? 0 : 20 * fs) - 44 * fs - S - (S ? 20 : 12) - 24)); }
    // large: the head beside the radar, from 480 high the 24 hours as a line, then the days or the hours.
    const S = Math.min(W * 0.38, H * 0.3), room = W - S - 2 * E - 12, chartH = H >= 480 ? 56 : 0, temps = next24.map(h => Math.round(F ? h.temp * 1.8 + 32 : h.temp)), iHi = next24.indexOf(hiH);
    return root(Row(M.fillMaxWidth(), { horizontalArrangement: Arrangement.spacedBy(12) }, Column(M.weight(1), heroRow(room), line15(meta(room)), Spacer(M.height(8)), slot(M, line15(hilo))), radar(S)),
      chartH ? Spacer(M.height(12)) : null, chartH ? Chart(M.fillMaxWidth().height(chartH), { type: "line", data: temps, smooth: true, xAxis: false, yAxis: false, mark: { at: iHi < 0 ? -1 : iHi, dot: 8, label: deg(hiH?.temp) } }) : null,
      chartH ? say(hiloLong, 13, Normal, K.soft, M.padding({ top: 4 }), { maxLines: 2 }) : null, Spacer(M.height(12)),
      list(H - 2 * E - 32 - Math.max(S, 112 * fs) - 12 - (chartH ? chartH + 50 : 0) - 24));
  },
};
