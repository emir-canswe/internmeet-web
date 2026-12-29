"""Ollama (yerel LLM) istemcisi. Yalnizca Python standart kutuphanesi kullanilir.

Model yerelde calisir; uygulama verisi, kod veya rapor hicbir harici servise gonderilmez.
"""
import json
import time
import urllib.error
import urllib.request


class LlmError(RuntimeError):
    pass


class Ollama:
    def __init__(self, base_url: str, model: str, timeout: int = 600):
        self.base_url = base_url.rstrip("/")
        self.model = model
        self.timeout = timeout
        self.calls = 0
        self.seconds = 0.0

    def _post(self, path: str, payload: dict) -> dict:
        req = urllib.request.Request(
            self.base_url + path,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
        )
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError) as e:
            raise LlmError(f"Ollama'ya ulasilamadi ({self.base_url}): {e}") from e

    def ensure_model(self) -> None:
        """Model yoksa indirir (CI'da ilk calistirmada)."""
        tags = self._get("/api/tags")
        names = {m.get("name") for m in tags.get("models", [])}
        if self.model not in names and f"{self.model}:latest" not in names:
            print(f"[llm] {self.model} indiriliyor...", flush=True)
            self._post("/api/pull", {"model": self.model, "stream": False})

    def _get(self, path: str) -> dict:
        try:
            with urllib.request.urlopen(self.base_url + path, timeout=30) as resp:
                return json.loads(resp.read().decode("utf-8"))
        except (urllib.error.URLError, TimeoutError) as e:
            raise LlmError(f"Ollama'ya ulasilamadi ({self.base_url}): {e}") from e

    def json(self, system: str, prompt: str, schema: dict | None = None, retries: int = 1) -> dict:
        """Modelden JSON yanit ister; schema verilirse Ollama yapilandirilmis cikti ile o bicime zorlar."""
        payload = {
            "model": self.model,
            "messages": [{"role": "system", "content": system}, {"role": "user", "content": prompt}],
            "format": schema or "json",
            "stream": False,
            "options": {"temperature": 0.2, "num_ctx": 8192, "seed": 42},
        }
        last_error = None
        for _ in range(retries + 1):
            started = time.time()
            data = self._post("/api/chat", payload)
            self.calls += 1
            self.seconds += time.time() - started
            content = data.get("message", {}).get("content", "")
            try:
                return json.loads(content)
            except json.JSONDecodeError as e:
                last_error = e
        raise LlmError(f"Model gecerli JSON uretmedi: {last_error}")
