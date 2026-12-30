import { API_BASE } from "../config/api";

export function loginHeaders(remember) {
  return remember ? { "X-Fuelytics-Remember": "true" } : {};
}

function normalizeBaseUrl(baseUrl) {
	return (baseUrl || "").replace(/\/$/, "");
}

export function buildApiUrl(path = "") {
	if (!path) {
		return normalizeBaseUrl(API_BASE);
	}

	if (/^https?:\/\//i.test(path)) {
		return path;
	}

	const normalizedBaseUrl = normalizeBaseUrl(API_BASE);
	const normalizedPath = path.replace(/^\/+/, "");

	if (!normalizedBaseUrl) {
		return `/${normalizedPath}`;
	}

	return `${normalizedBaseUrl}/${normalizedPath}`;
}

let currentUser = null;
let revision = 0;

export function bindSession(userId) {
  currentUser = userId || null;
  revision++;
}

export async function apiFetch(path, options = {}) {
	const { headers = {}, body, ...restOptions } = options;
	if (!path.startsWith("/api/")) throw new Error("Ruta de API no válida");
	const finalHeaders = new Headers(headers);
	const requestRevision = revision;
	finalHeaders.set("X-Fuelytics", "web");
	if (currentUser && path !== "/api/users/session") finalHeaders.set("X-Fuelytics-User", String(currentUser));

	if (body && !(body instanceof FormData) && !finalHeaders.has("Content-Type")) {
		finalHeaders.set("Content-Type", "application/json");
	}

	const requestBody =
		body && finalHeaders.get("Content-Type") === "application/json" && typeof body !== "string"
			? JSON.stringify(body)
			: body;

	try {
		const response = await fetch(buildApiUrl(path), {
			...restOptions,
			credentials: "include",
			headers: finalHeaders,
			body: requestBody,
		});

		if (response.status === 401 && currentUser && requestRevision === revision && path !== "/api/users/session") {
			window.dispatchEvent(new Event("fuelytics:unauthorized"));
		}

		if (response.ok && requestRevision === revision) {
			const badges = response.headers.get("X-Fuelytics-Badge");
			if (badges) {
				const labels = badges.split(",").map(value => new URLSearchParams("label=" + value.trim()).get("label"));
				window.dispatchEvent(new CustomEvent("fuelytics:badges", { detail: labels }));
			}
		}

		return response;
	} catch (error) {
		if (error.name === "TypeError" && error.message.includes("Failed to fetch")) {
			throw new Error("Error al conectar con el servidor.", { cause: error });
		}
		throw error;
	}
}

export async function apiJson(path, options = {}) {
	const response = await apiFetch(path, options);
	const payload = await response.json().catch(() => ({}));

	if (!response.ok) {
		const error = new Error(payload.message || payload.detail || payload.error || "Error en la solicitud");
		error.status = response.status;
		error.fields = payload.fields || {};
		throw error;
	}

	return payload;
}
