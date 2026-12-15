import {
	env,
	createExecutionContext,
	waitOnExecutionContext,
} from "cloudflare:test";
import { describe, it, expect } from "vitest";
import worker, { extractJsonText } from "../src";

async function callWorker(request) {
	const ctx = createExecutionContext();
	const response = await worker.fetch(request, env, ctx);
	await waitOnExecutionContext(ctx);
	return response;
}

describe("Jarvis Worker", () => {
	it("returns 404 for unknown routes", async () => {
		const response = await callWorker(new Request("https://example.com/message"));
		expect(response.status).toBe(404);
	});

	it("validates the /command request body", async () => {
		const missingSpeech = await callWorker(
			new Request("https://example.com/command", {
				method: "POST",
				headers: { "content-type": "application/json" },
				body: JSON.stringify({ deviceId: "test-device" }),
			}),
		);
		expect(missingSpeech.status).toBe(400);

		const missingDevice = await callWorker(
			new Request("https://example.com/command", {
				method: "POST",
				headers: { "content-type": "application/json" },
				body: JSON.stringify({ speech: "open WhatsApp" }),
			}),
		);
		expect(missingDevice.status).toBe(400);
	});

	it("extracts JSON from a fenced Groq response", () => {
		expect(
			extractJsonText('```json\n{"action":"open_app","target":"WhatsApp"}\n```'),
		).toBe('{"action":"open_app","target":"WhatsApp"}');
	});
});
