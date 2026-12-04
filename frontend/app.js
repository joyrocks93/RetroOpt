const CATALOG_BASE = "http://localhost:8081";
const BOOKING_BASE = "http://localhost:8082";

const state = {
  category: "",
  selectedEventId: null,
  selectedShowId: null,
  seatMap: null,
  selectedSeatIds: new Set(),
  autoRefreshTimer: null
};

const el = {
  catalogHealth: document.getElementById("catalog-health"),
  bookingHealth: document.getElementById("booking-health"),
  userSelect: document.getElementById("user-select"),
  btnRandomUser: document.getElementById("btn-random-user"),
  btnReloadEvents: document.getElementById("btn-reload-events"),
  eventsList: document.getElementById("events-list"),
  showsList: document.getElementById("shows-list"),
  showTitle: document.getElementById("show-title"),
  showMeta: document.getElementById("show-meta"),
  statTotal: document.getElementById("stat-total"),
  statAvailable: document.getElementById("stat-available"),
  statLocked: document.getElementById("stat-locked"),
  statBooked: document.getElementById("stat-booked"),
  seatGrid: document.getElementById("seat-grid"),
  autoRefreshToggle: document.getElementById("auto-refresh-toggle"),
  raceModeToggle: document.getElementById("race-mode-toggle"),
  btnRefreshSeats: document.getElementById("btn-refresh-seats"),
  selectedCount: document.getElementById("selected-count"),
  selectedSeatsList: document.getElementById("selected-seats-list"),
  totalAmount: document.getElementById("total-amount"),
  idempotencyKey: document.getElementById("idempotency-key"),
  btnNewKey: document.getElementById("btn-new-key"),
  btnClearSelection: document.getElementById("btn-clear-selection"),
  btnBook: document.getElementById("btn-book"),
  bookingResult: document.getElementById("booking-result"),
  lookupBookingId: document.getElementById("lookup-booking-id"),
  btnLookup: document.getElementById("btn-lookup"),
  apiLog: document.getElementById("api-log"),
  btnClearLog: document.getElementById("btn-clear-log")
};

function newUuid() {
  if (window.crypto && crypto.randomUUID) {
    return crypto.randomUUID();
  }
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    const v = c === "x" ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

function appendLog(type, message) {
  const time = new Date().toLocaleTimeString();
  const row = document.createElement("div");
  row.className = `log-entry log-${type}`;
  row.textContent = `[${time}] ${message}`;
  el.apiLog.prepend(row);
}

async function apiFetch(url, options = {}) {
  const start = performance.now();
  const res = await fetch(url, options);
  const elapsed = Math.round(performance.now() - start);
  const text = await res.text();
  let data = null;
  try {
    data = text ? JSON.parse(text) : null;
  } catch {
    data = { raw: text };
  }
  return { ok: res.ok, status: res.status, elapsed, data };
}

async function checkHealth() {
  try {
    const r = await apiFetch(`${CATALOG_BASE}/actuator/health`);
    el.catalogHealth.textContent = `Catalog (8081): ${r.data?.status || r.status}`;
    el.catalogHealth.className = `pill ${r.ok ? "pill-ok" : "pill-err"}`;
  } catch {
    el.catalogHealth.textContent = "Catalog (8081): DOWN";
    el.catalogHealth.className = "pill pill-err";
  }

  try {
    const r = await apiFetch(`${BOOKING_BASE}/actuator/health`);
    el.bookingHealth.textContent = `Booking (8082): ${r.data?.status || r.status}`;
    el.bookingHealth.className = `pill ${r.ok ? "pill-ok" : "pill-err"}`;
  } catch {
    el.bookingHealth.textContent = "Booking (8082): DOWN";
    el.bookingHealth.className = "pill pill-err";
  }
}

async function loadEvents() {
  const query = state.category ? `?category=${encodeURIComponent(state.category)}` : "";
  try {
    const res = await apiFetch(`${CATALOG_BASE}/api/v1/events${query}`);
    if (!res.ok) {
      el.eventsList.innerHTML = `<p class="muted">Failed to load events (${res.status}).</p>`;
      return;
    }
    const events = res.data || [];
    appendLog("info", `GET /api/v1/events -> ${res.status} (${events.length} events, ${res.elapsed}ms)`);
    renderEvents(events);

    if (events.length > 0 && !state.selectedEventId) {
      selectEvent(events[0].id);
    }
  } catch (err) {
    el.eventsList.innerHTML = `<p class="muted">Cannot reach catalog-service on 8081.</p>`;
    appendLog("err", `GET /api/v1/events failed: ${err.message}`);
  }
}

function renderEvents(events) {
  if (events.length === 0) {
    el.eventsList.innerHTML = `<p class="muted">No active events found.</p>`;
    return;
  }
  el.eventsList.innerHTML = "";
  events.forEach((ev) => {
    const card = document.createElement("div");
    card.className = `list-card ${state.selectedEventId === ev.id ? "active" : ""}`;
    card.innerHTML = `
      <div class="card-title"><span class="tag">${escapeHtml(ev.category)}</span>${escapeHtml(ev.title)}</div>
      <div class="card-sub">${ev.durationMinutes} mins &bull; ${escapeHtml(ev.status)}</div>
    `;
    card.addEventListener("click", () => selectEvent(ev.id));
    el.eventsList.appendChild(card);
  });
}

async function selectEvent(eventId) {
  state.selectedEventId = eventId;
  state.selectedShowId = null;
  state.selectedSeatIds.clear();
  updateSelectionSummary();

  // Re-highlight selected event card
  document.querySelectorAll("#events-list .list-card").forEach((c) => c.classList.remove("active"));
  loadEventsListHighlight(eventId);

  const res = await apiFetch(`${CATALOG_BASE}/api/v1/events/${eventId}/shows`);
  if (!res.ok) {
    el.showsList.innerHTML = `<p class="muted">Failed to load shows.</p>`;
    return;
  }
  const shows = res.data || [];
  appendLog("info", `GET /events/${shortId(eventId)}/shows -> ${res.status} (${shows.length} shows, ${res.elapsed}ms)`);
  renderShows(shows);

  if (shows.length > 0) {
    selectShow(shows[0].id);
  }
}

function loadEventsListHighlight(eventId) {
  // Simply reload events list cleanly without resetting selectedShow
  const query = state.category ? `?category=${encodeURIComponent(state.category)}` : "";
  apiFetch(`${CATALOG_BASE}/api/v1/events${query}`).then((res) => {
    if (res.ok) renderEvents(res.data || []);
  });
}

function renderShows(shows) {
  if (shows.length === 0) {
    el.showsList.innerHTML = `<p class="muted">No shows scheduled for this event.</p>`;
    return;
  }
  el.showsList.innerHTML = "";
  shows.forEach((s) => {
    const card = document.createElement("div");
    card.className = `list-card ${state.selectedShowId === s.id ? "active" : ""}`;
    const when = new Date(s.startsAt).toLocaleString();
    card.innerHTML = `
      <div class="card-title">${escapeHtml(s.venueName)} (${escapeHtml(s.city)})</div>
      <div class="card-sub">${escapeHtml(when)} &bull; Base ${escapeHtml(s.currency)} ${s.basePrice} &bull; <strong>${escapeHtml(s.status)}</strong></div>
    `;
    card.addEventListener("click", () => selectShow(s.id));
    el.showsList.appendChild(card);
  });
}

async function selectShow(showId) {
  state.selectedShowId = showId;
  state.selectedSeatIds.clear();
  updateSelectionSummary();

  const detailRes = await apiFetch(`${CATALOG_BASE}/api/v1/shows/${showId}`);
  if (detailRes.ok) {
    const show = detailRes.data;
    el.showTitle.textContent = show.event.title;
    el.showMeta.textContent = `${show.venue.name}, ${show.venue.city} • ${new Date(show.startsAt).toLocaleString()} • ${show.status}`;
  }

  if (state.selectedEventId) {
    const showsRes = await apiFetch(`${CATALOG_BASE}/api/v1/events/${state.selectedEventId}/shows`);
    if (showsRes.ok) renderShows(showsRes.data || []);
  }

  await refreshSeatMap(true);
}

async function refreshSeatMap(logCall = false) {
  if (!state.selectedShowId) return;
  try {
    const res = await apiFetch(`${CATALOG_BASE}/api/v1/shows/${state.selectedShowId}/seats`);
    if (!res.ok) return;
    state.seatMap = res.data;

    // Drop any selected seats that are no longer AVAILABLE (unless race test mode is checked)
    if (!el.raceModeToggle.checked) {
      const availIds = new Set(
        state.seatMap.seats.filter((s) => s.status === "AVAILABLE").map((s) => s.id)
      );
      for (const id of Array.from(state.selectedSeatIds)) {
        if (!availIds.has(id)) state.selectedSeatIds.delete(id);
      }
    }

    el.statTotal.textContent = state.seatMap.totalSeats;
    el.statAvailable.textContent = state.seatMap.availableSeats;
    el.statLocked.textContent = state.seatMap.lockedSeats;
    el.statBooked.textContent = state.seatMap.bookedSeats;

    renderSeatGrid(state.seatMap.seats);
    updateSelectionSummary();

    if (logCall) {
      appendLog("info", `GET /shows/${shortId(state.selectedShowId)}/seats -> ${res.status} (${state.seatMap.availableSeats} avail, ${res.elapsed}ms)`);
    }
  } catch (err) {
    appendLog("err", `Seat map refresh failed: ${err.message}`);
  }
}

function renderSeatGrid(seats) {
  const bySection = new Map();
  seats.forEach((seat) => {
    if (!bySection.has(seat.section)) bySection.set(seat.section, new Map());
    const rows = bySection.get(seat.section);
    if (!rows.has(seat.rowLabel)) rows.set(seat.rowLabel, []);
    rows.get(seat.rowLabel).push(seat);
  });

  el.seatGrid.innerHTML = "";
  const raceMode = el.raceModeToggle.checked;

  bySection.forEach((rows, sectionName) => {
    const sectionDiv = document.createElement("div");
    sectionDiv.className = "section-block";

    const firstSeat = rows.values().next().value[0];
    const title = document.createElement("div");
    title.className = "section-title";
    title.textContent = `Section: ${sectionName} (INR ${firstSeat.price})`;
    sectionDiv.appendChild(title);

    rows.forEach((rowSeats, rowLabel) => {
      const rowDiv = document.createElement("div");
      rowDiv.className = "seat-row";

      const labelSpan = document.createElement("span");
      labelSpan.className = "row-label";
      labelSpan.textContent = rowLabel;
      rowDiv.appendChild(labelSpan);

      rowSeats.forEach((seat) => {
        const isSelected = state.selectedSeatIds.has(seat.id);
        const btn = document.createElement("button");
        const statusClass = isSelected ? "SELECTED" : seat.status;
        btn.className = `seat-btn ${statusClass} ${seat.status === "LOCKED" && raceMode ? "race-clickable" : ""}`;
        btn.textContent = `${rowLabel}${seat.seatNumber}`;
        btn.title = `${seat.section} ${seat.rowLabel}-${seat.seatNumber} | INR ${seat.price} | ${seat.status}`;

        const clickable = seat.status === "AVAILABLE" || (seat.status === "LOCKED" && raceMode);
        btn.disabled = !clickable;

        btn.addEventListener("click", () => {
          if (state.selectedSeatIds.has(seat.id)) {
            state.selectedSeatIds.delete(seat.id);
          } else {
            if (state.selectedSeatIds.size >= 10) {
              appendLog("err", "Max 10 seats allowed per booking.");
              return;
            }
            state.selectedSeatIds.add(seat.id);
          }
          renderSeatGrid(state.seatMap.seats);
          updateSelectionSummary();
        });

        rowDiv.appendChild(btn);
      });

      sectionDiv.appendChild(rowDiv);
    });

    el.seatGrid.appendChild(sectionDiv);
  });
}

function updateSelectionSummary() {
  const count = state.selectedSeatIds.size;
  el.selectedCount.textContent = count;
  el.btnBook.disabled = count === 0 || !state.selectedShowId;

  if (count === 0 || !state.seatMap) {
    el.selectedSeatsList.innerHTML = `<p class="muted">Click available seats on the grid to select.</p>`;
    el.totalAmount.textContent = "INR 0.00";
    return;
  }

  const seatById = new Map(state.seatMap.seats.map((s) => [s.id, s]));
  el.selectedSeatsList.innerHTML = "";
  let total = 0;

  state.selectedSeatIds.forEach((id) => {
    const seat = seatById.get(id);
    if (!seat) return;
    total += Number(seat.price);
    const item = document.createElement("div");
    item.className = "selected-item";
    item.innerHTML = `<span>${escapeHtml(seat.section)} &bull; ${escapeHtml(seat.rowLabel)}${escapeHtml(seat.seatNumber)}</span><strong>INR ${Number(seat.price).toFixed(2)}</strong>`;
    el.selectedSeatsList.appendChild(item);
  });

  el.totalAmount.textContent = `INR ${total.toFixed(2)}`;
}

async function submitBooking() {
  if (!state.selectedShowId || state.selectedSeatIds.size === 0) return;

  const payload = {
    userId: el.userSelect.value,
    showId: state.selectedShowId,
    seatIds: Array.from(state.selectedSeatIds)
  };
  const idemKey = el.idempotencyKey.value;

  el.btnBook.disabled = true;
  el.btnBook.textContent = "Reserving...";

  try {
    const res = await apiFetch(`${BOOKING_BASE}/api/v1/bookings`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "Idempotency-Key": idemKey
      },
      body: JSON.stringify(payload)
    });

    if (res.ok) {
      const b = res.data;
      appendLog("ok", `POST /api/v1/bookings -> ${res.status} CREATED booking=${shortId(b.bookingId)} (${res.elapsed}ms)`);
      showBookingSuccess(b);
      el.lookupBookingId.value = b.bookingId;
      state.selectedSeatIds.clear();
      el.idempotencyKey.value = newUuid();
      await refreshSeatMap(false);
    } else {
      const msg = res.data?.message || JSON.stringify(res.data);
      appendLog("err", `POST /api/v1/bookings -> ${res.status} CONFLICT/ERROR: ${msg} (${res.elapsed}ms)`);
      showBookingError(res.status, msg);
      await refreshSeatMap(false);
    }
  } catch (err) {
    appendLog("err", `POST /api/v1/bookings network error: ${err.message}`);
    showBookingError("NET", err.message);
  } finally {
    el.btnBook.textContent = "Reserve Selected Seats";
    updateSelectionSummary();
  }
}

async function lookupBooking() {
  const id = el.lookupBookingId.value.trim();
  if (!id) return;
  try {
    const res = await apiFetch(`${BOOKING_BASE}/api/v1/bookings/${encodeURIComponent(id)}`);
    if (res.ok) {
      appendLog("ok", `GET /bookings/${shortId(id)} -> ${res.status} (${res.data.status}, ${res.elapsed}ms)`);
      showBookingSuccess(res.data);
    } else {
      const msg = res.data?.message || `HTTP ${res.status}`;
      appendLog("err", `GET /bookings/${shortId(id)} -> ${res.status}: ${msg}`);
      showBookingError(res.status, msg);
    }
  } catch (err) {
    appendLog("err", `Lookup failed: ${err.message}`);
  }
}

function showBookingSuccess(b) {
  el.bookingResult.className = "booking-result success";
  el.bookingResult.innerHTML = `
    <div><strong>Booking Confirmed (Hold):</strong> <code>${escapeHtml(b.bookingId)}</code></div>
    <div>Status: <strong>${escapeHtml(b.status)}</strong> &bull; Total: <strong>${escapeHtml(b.currency)} ${b.totalAmount}</strong></div>
    <div>Seats locked: ${b.seats.length} &bull; Expires: ${new Date(b.expiresAt).toLocaleTimeString()}</div>
  `;
}

function showBookingError(status, message) {
  el.bookingResult.className = "booking-result error";
  el.bookingResult.innerHTML = `
    <div><strong>HTTP ${escapeHtml(String(status))}</strong></div>
    <div>${escapeHtml(message)}</div>
  `;
}

function setupAutoRefresh() {
  if (state.autoRefreshTimer) {
    clearInterval(state.autoRefreshTimer);
    state.autoRefreshTimer = null;
  }
  if (el.autoRefreshToggle.checked) {
    state.autoRefreshTimer = setInterval(() => refreshSeatMap(false), 4000);
  }
}

function shortId(uuid) {
  return uuid ? uuid.slice(0, 8) : "";
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

// Wire event listeners
document.querySelectorAll(".filter-bar .chip").forEach((chip) => {
  chip.addEventListener("click", () => {
    document.querySelectorAll(".filter-bar .chip").forEach((c) => c.classList.remove("active"));
    chip.classList.add("active");
    state.category = chip.dataset.category || "";
    state.selectedEventId = null;
    loadEvents();
  });
});

el.btnRandomUser.addEventListener("click", () => {
  const uuid = newUuid();
  const opt = document.createElement("option");
  opt.value = uuid;
  opt.textContent = `Custom (${uuid.slice(0, 8)}...)`;
  el.userSelect.appendChild(opt);
  el.userSelect.value = uuid;
  appendLog("info", `Switched active user to ${uuid}`);
});

el.btnReloadEvents.addEventListener("click", loadEvents);
el.btnRefreshSeats.addEventListener("click", () => refreshSeatMap(true));
el.autoRefreshToggle.addEventListener("change", setupAutoRefresh);
el.raceModeToggle.addEventListener("change", () => {
  if (state.seatMap) renderSeatGrid(state.seatMap.seats);
});
el.btnNewKey.addEventListener("click", () => {
  el.idempotencyKey.value = newUuid();
});
el.btnClearSelection.addEventListener("click", () => {
  state.selectedSeatIds.clear();
  if (state.seatMap) renderSeatGrid(state.seatMap.seats);
  updateSelectionSummary();
});
el.btnBook.addEventListener("click", submitBooking);
el.btnLookup.addEventListener("click", lookupBooking);
el.btnClearLog.addEventListener("click", () => {
  el.apiLog.innerHTML = "";
});

// Boot
el.idempotencyKey.value = newUuid();
checkHealth();
setInterval(checkHealth, 10000);
loadEvents();
setupAutoRefresh();
