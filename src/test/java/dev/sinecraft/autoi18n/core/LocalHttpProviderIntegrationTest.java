package dev.sinecraft.autoi18n.core;

import dev.sinecraft.autoi18n.core.provider.JdkHttpTransport;
import dev.sinecraft.autoi18n.core.provider.ProviderContext;
import dev.sinecraft.autoi18n.core.provider.ProviderException;
import dev.sinecraft.autoi18n.core.provider.ProviderRegistry;
import dev.sinecraft.autoi18n.core.provider.TranslationItem;
import dev.sinecraft.autoi18n.core.provider.TranslationProvider;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalHttpProviderIntegrationTest {
	private record CapturedRequest(String requestLine, Map<String, String> headers, String body) {
	}

	private static final class MiniHttpServer implements AutoCloseable {
		private final ServerSocket server;
		private final Thread thread;
		private final AtomicBoolean running = new AtomicBoolean(true);
		private final List<CapturedRequest> requests = new CopyOnWriteArrayList<>();
		private final boolean stall;

		MiniHttpServer(boolean stall, String responseBody) throws IOException {
			this.stall = stall;
			this.server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress());
			this.thread = new Thread(() -> {
				while (running.get()) {
					try (Socket socket = server.accept()) {
						if (stall) {
							try {
								Thread.sleep(4000);
							} catch (InterruptedException ignored) {
								Thread.currentThread().interrupt();
							}
							continue;
						}
						java.io.InputStream input = socket.getInputStream();
						String requestLine = readLine(input);
						Map<String, String> headers = new LinkedHashMap<>();
						String line;
						while (!(line = readLine(input)).isEmpty()) {
							int colon = line.indexOf(':');
							if (colon > 0) {
								headers.put(line.substring(0, colon).trim().toLowerCase(java.util.Locale.ROOT),
									line.substring(colon + 1).trim());
							}
						}
						int length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
						byte[] bodyBytes = new byte[length];
						int read = 0;
						while (read < length) {
							int r = input.read(bodyBytes, read, length - read);
							if (r < 0) {
								break;
							}
							read += r;
						}
						requests.add(new CapturedRequest(requestLine, headers, new String(bodyBytes, 0, read, StandardCharsets.UTF_8)));
						byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
						OutputStream output = socket.getOutputStream();
						output.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: "
							+ body.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
						output.write(body);
						output.flush();
					} catch (IOException e) {
						if (running.get() && !stall) {
							// Socket closed during shutdown.
						}
					}
				}
			}, "mini-http-test-server");
			this.thread.setDaemon(true);
			this.thread.start();
		}

		int port() {
			return server.getLocalPort();
		}

		private static String readLine(java.io.InputStream input) throws IOException {
			StringBuilder builder = new StringBuilder();
			int previous = -1;
			int current;
			while ((current = input.read()) != -1) {
				if (current == '\n') {
					break;
				}
				if (current != '\r') {
					builder.append((char) current);
				}
				previous = current;
			}
			if (current == -1 && builder.isEmpty() && previous == -1) {
				return "";
			}
			return builder.toString();
		}

		@Override
		public void close() throws IOException {
			running.set(false);
			server.close();
		}
	}

	@Test
	void openAiCompatibleProviderWorksOverRealLocalhostHttp() throws Exception {
		String response = "{\"choices\":[{\"message\":{\"content\":\"{\\\"a\\\":\\\"你好 %s\\\",\\\"b\\\":\\\"世界\\\"}\"}}]}";
		try (MiniHttpServer server = new MiniHttpServer(false, response)) {
			ProviderProfile profile = new ProviderProfile("local", "openai_compatible");
			profile.settings.put("baseUrl", "http://127.0.0.1:" + server.port() + "/v1");
			profile.settings.put("model", "local-test-model");
			profile.settings.put("apiKey", "local-test-secret-key");
			TranslationProvider provider = ProviderRegistry.builtin().create(profile, new ProviderContext(new JdkHttpTransport(), 5, 0));
			Map<String, String> result = provider.translateBatch(
				List.of(new TranslationItem("a", "Hello %s"), new TranslationItem("b", "World")), "en_us", "zh_cn",
				CancellationToken.none());
			assertEquals(Map.of("a", "你好 %s", "b", "世界"), result);
			assertEquals(1, server.requests.size());
			CapturedRequest request = server.requests.getFirst();
			assertEquals("POST /v1/chat/completions HTTP/1.1", request.requestLine());
			assertEquals("application/json; charset=UTF-8", request.headers().get("content-type"));
			assertTrue(request.headers().get("authorization") != null && request.headers().get("authorization").startsWith("Bearer "));
			JsonAssertions.assertHasModelAndMessages(request.body());
		}
	}

	@Test
	void requestTimesOutAndReportsRetryableNetworkError() throws Exception {
		try (MiniHttpServer server = new MiniHttpServer(true, "")) {
			ProviderProfile profile = new ProviderProfile("stall", "openai_compatible");
			profile.settings.put("baseUrl", "http://127.0.0.1:" + server.port() + "/v1");
			profile.settings.put("model", "m");
			TranslationProvider provider = ProviderRegistry.builtin().create(profile, new ProviderContext(new JdkHttpTransport(), 1, 0));
			long start = System.nanoTime();
			ProviderException error = assertThrows(ProviderException.class, () -> provider.translateBatch(
				List.of(new TranslationItem("a", "A")), "en_us", "zh_cn", CancellationToken.none()));
			long elapsedMillis = (System.nanoTime() - start) / 1_000_000L;
			assertEquals("network_error", error.code());
			assertTrue(error.retryable());
			assertTrue(error.getMessage().toLowerCase(java.util.Locale.ROOT).contains("timed out"));
			assertFalse(elapsedMillis > 3500, "timeout must abort quickly, took " + elapsedMillis + "ms");
			assertFalse(error.getMessage().contains("local-test-secret-key"));
		}
	}

	private static final class JsonAssertions {
		private static void assertHasModelAndMessages(String body) {
			com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(body).getAsJsonObject();
			assertEquals("local-test-model", root.get("model").getAsString());
			assertEquals(2, root.getAsJsonArray("messages").size());
			String user = root.getAsJsonArray("messages").get(1).getAsJsonObject().get("content").getAsString();
			assertTrue(user.contains("\"Hello %s\""));
		}
	}
}
