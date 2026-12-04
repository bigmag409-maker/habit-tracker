"use strict";

const get = (id) => document.getElementById(id);
const state = {
  profile: null,
  habits: [],
  todayHabits: [],
  week: null,
  loading: false,
  marking: false,
  saving: false
};
const colors = new Set(["green", "purple", "orange", "blue"]);
const localWeekdays = ["Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс"];
const moscowDay = new Intl.DateTimeFormat("sv-SE", { timeZone: "Europe/Moscow" });
const fullDay = new Intl.DateTimeFormat("ru", { timeZone: "UTC", weekday: "long", day: "numeric", month: "long" });
const rangeDay = new Intl.DateTimeFormat("ru", { timeZone: "UTC", day: "numeric", month: "short" });

function dateValue(key) {
  return new Date(key + "T12:00:00Z");
}

function offset(key, days) {
  const date = dateValue(key);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function today() {
  return moscowDay.format(new Date());
}

function currentWeek() {
  const key = today();
  return offset(key, -((dateValue(key).getUTCDay() + 6) % 7));
}

function showError(element, message = "") {
  element.textContent = message;
  element.hidden = !message;
}

async function api(path, method = "GET", data) {
  const headers = {};
  if (state.profile) {
    headers["X-Profile-Id"] = state.profile.id;
  }
  if (data !== undefined) {
    headers["Content-Type"] = "application/json";
  }
  let response;
  try {
    response = await fetch(path, { method, headers, body: data === undefined ? undefined : JSON.stringify(data) });
  } catch {
    throw new Error("Связь с сервером прервалась. Попробуйте ещё раз.");
  }
  const value = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(value.error || "Запрос не выполнен. Попробуйте ещё раз.");
    error.status = response.status;
    throw error;
  }
  return value;
}

function renderStats() {
  const count = state.habits.reduce((sum, habit) => sum + habit.completedDates.length, 0);
  const total = state.habits.length * 7;
  const percent = total ? Math.round(count / total * 100) : 0;
  const percentSign = document.createElement("span");
  percentSign.textContent = "%";
  get("percent").replaceChildren(String(percent), percentSign);
  get("progress").value = percent;
  get("week-count").textContent = count;
  get("progress-detail").textContent = total
    ? `${count} из ${total} возможных отметок за выбранную неделю`
    : "Добавьте первую привычку, чтобы начать.";
  const completedToday = state.todayHabits.filter((habit) => habit.completedDates.includes(today())).length;
  get("day-count").textContent = `${completedToday} из ${state.todayHabits.length}`;
}

function render() {
  const now = today();
  const keys = localWeekdays.map((_, index) => offset(state.week, index));
  get("today-label").textContent = fullDay.format(dateValue(now));
  get("week-label").textContent = `${rangeDay.format(dateValue(keys[0]))} — ${rangeDay.format(dateValue(keys[6]))}`;
  get("previous").disabled = state.loading || state.marking;
  get("current").disabled = state.loading || state.marking;
  get("next").disabled = state.loading || state.marking || state.week >= currentWeek();
  get("profile-name").textContent = state.profile?.name || "Мой профиль";
  get("avatar").textContent = state.profile?.name[0]?.toUpperCase() || "○";
  get("empty").hidden = state.habits.length > 0 || state.loading;
  const heading = get("day-headings");
  while (heading.children.length > 1) {
    heading.lastElementChild.remove();
  }
  keys.forEach((key, index) => {
    const th = document.createElement("th");
    th.scope = "col";
    th.className = "day-header";
    if (key === now) {
      th.classList.add("today");
      th.setAttribute("aria-current", "date");
    }
    const number = document.createElement("small");
    number.textContent = dateValue(key).getUTCDate();
    th.append(localWeekdays[index], number);
    heading.append(th);
  });
  const rows = state.habits.map((habit) => {
    const row = document.createElement("tr");
    const header = document.createElement("th");
    header.scope = "row";
    const label = document.createElement("span");
    label.className = "habit-label";
    const dot = document.createElement("span");
    dot.classList.add("dot", colors.has(habit.color) ? habit.color : "green");
    dot.setAttribute("aria-hidden", "true");
    const details = document.createElement("span");
    details.textContent = habit.title;
    const streak = document.createElement("small");
    streak.className = "habit-streak";
    streak.textContent = "Лучшая серия: " + habit.bestStreak + " дн.";
    details.append(streak);
    label.append(dot, details);
    header.append(label);
    row.append(header);
    keys.forEach((key) => {
      const completed = habit.completedDates.includes(key);
      const cell = document.createElement("td");
      const button = document.createElement("button");
      button.type = "button";
      button.className = "check";
      button.dataset.key = key;
      button.dataset.habit = habit.id;
      button.textContent = completed ? "✓" : "";
      button.setAttribute("aria-pressed", String(completed));
      button.setAttribute("aria-label", `${habit.title}, ${fullDay.format(dateValue(key))}`);
      button.disabled = state.loading || state.marking || key > now;
      button.addEventListener("click", () => mark(habit, key, completed));
      cell.append(button);
      row.append(cell);
    });
    return row;
  });
  get("habit-rows").replaceChildren(...rows);
  renderStats();
}

async function load(week) {
  if (state.loading || state.marking) return;
  showError(get("page-error"));
  state.loading = true;
  render();
  try {
    const habits = state.profile ? await api("/api/habits?week=" + week) : [];
    state.week = week;
    state.habits = habits;
    if (week === currentWeek()) {
      state.todayHabits = habits;
    }
  } catch (error) {
    showError(get("page-error"), error.message);
  } finally {
    state.loading = false;
    render();
  }
}

async function mark(habit, key, completed) {
  if (state.marking || state.loading) return;
  state.marking = true;
  showError(get("page-error"));
  render();
  try {
    await api("/api/habits/" + habit.id + "/check-ins/" + key, completed ? "DELETE" : "PUT");
    state.habits = await api("/api/habits?week=" + state.week);
    if (state.week === currentWeek()) {
      state.todayHabits = state.habits;
    }
    get("announcement").textContent = completed ? "Отметка снята" : "Выполнение отмечено";
  } catch (error) {
    showError(get("page-error"), error.message);
  } finally {
    state.marking = false;
    render();
    get("habit-rows").querySelector(`[data-habit="${habit.id}"][data-key="${key}"]`)?.focus();
  }
}

function openForm() {
  get("habit-form").reset();
  showError(get("form-error"));
  get("name-field").hidden = Boolean(state.profile);
  get("name-input").required = !state.profile;
  get("habit-dialog").showModal();
  get(state.profile ? "title-input" : "name-input").focus();
}

async function saveHabit(event) {
  event.preventDefault();
  if (state.saving) return;
  state.saving = true;
  get("save").disabled = true;
  get("dialog-close").disabled = true;
  showError(get("form-error"));
  try {
    if (!state.profile) {
      state.profile = await api("/api/profiles", "POST", { name: get("name-input").value.trim() });
      localStorage.setItem("habit-tracker-profile", state.profile.id);
      get("name-field").hidden = true;
      get("name-input").required = false;
    }
    const color = new FormData(get("habit-form")).get("color");
    await api("/api/habits", "POST", { title: get("title-input").value.trim(), color });
    get("habit-dialog").close();
    await load(currentWeek());
    get("announcement").textContent = "Привычка добавлена";
  } catch (error) {
    showError(get("form-error"), error.message);
  } finally {
    state.saving = false;
    get("save").disabled = false;
    get("dialog-close").disabled = false;
  }
}

async function initialize() {
  state.week = currentWeek();
  render();
  const profile = localStorage.getItem("habit-tracker-profile");
  if (profile) {
    try {
      state.profile = await api("/api/profiles/" + encodeURIComponent(profile));
    } catch (error) {
      if (error.status !== 404) {
        showError(get("page-error"), error.message);
        return;
      }
      localStorage.removeItem("habit-tracker-profile");
    }
  }
  await load(state.week);
}

document.querySelectorAll("[data-add]").forEach((button) => button.addEventListener("click", openForm));
document.querySelectorAll("nav a").forEach((link) => link.addEventListener("click", () => {
  document.querySelector("nav .selected")?.classList.remove("selected");
  link.classList.add("selected");
}));
get("habit-dialog").addEventListener("cancel", (event) => {
  if (state.saving) event.preventDefault();
});
get("dialog-close").addEventListener("click", () => get("habit-dialog").close());
get("habit-form").addEventListener("submit", saveHabit);
get("previous").addEventListener("click", () => load(offset(state.week, -7)));
get("current").addEventListener("click", () => load(currentWeek()));
get("next").addEventListener("click", () => {
  if (state.week < currentWeek()) load(offset(state.week, 7));
});
initialize();
