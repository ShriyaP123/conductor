import type { UploadedDocument, Health, ProviderInfo, RunDetail, RunSummary, StartOptions } from "./types";

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const res = await fetch(url, init);
  if (!res.ok) {
    let msg = `${res.status} ${res.statusText}`;
    try {
      const body = await res.json();
      if (body?.error) msg = body.error;
    } catch { /* body was not JSON */ }
    throw new Error(msg);
  }
  if (res.status === 204) return undefined as T;   // e.g. DELETE: no body
  return res.json() as Promise<T>;
}

const post = (url: string, body?: unknown) =>
  request<{ id: number }>(url, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  });

export const api = {
  health: () => request<Health>("/api/health"),
  providers: () => request<ProviderInfo[]>("/api/providers"),
  listRuns: () => request<RunSummary[]>("/api/runs"),
  getRun: (id: number) => request<RunDetail>(`/api/runs/${id}`),
  /** Reads the text out of a PDF (the file itself is not stored). */
  extractPdf: (file: File) => {
    const form = new FormData();
    form.append("file", file);
    return request<UploadedDocument>("/api/documents", { method: "POST", body: form });
  },
  startRun: (options: StartOptions) => post("/api/runs", options),
  cancel: (id: number) => request<{ cancelling: boolean }>(`/api/runs/${id}/cancel`, { method: "POST" }),
  deleteRun: (id: number) => request<void>(`/api/runs/${id}`, { method: "DELETE" }),
  /** Live updates pushed by the server (server-sent events). */
  streamUrl: (id: number) => `/api/runs/${id}/stream`,
  replay: (id: number) => post(`/api/runs/${id}/replay`),
};
