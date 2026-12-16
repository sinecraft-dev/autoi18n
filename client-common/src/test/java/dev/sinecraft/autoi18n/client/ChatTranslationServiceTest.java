package dev.sinecraft.autoi18n.client;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatTranslationServiceTest {
	@Test
	void translatesOnceThenServesRepeatedMessagesFromCache() {
		AtomicInteger calls = new AtomicInteger();
		List<String> delivered = new ArrayList<>();
		ChatTranslationService service = new ChatTranslationService(Runnable::run, (Runnable task) -> task.run());
		ChatTranslationService.Translator translator = (text, locale) -> {
			calls.incrementAndGet();
			assertEquals("zh_cn", locale);
			return "你好";
		};

		service.submit("  Hello  ", "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("Hello", "zh_cn", translator, translated -> delivered.add(translated));

		assertEquals(1, calls.get());
		assertEquals(List.of("你好", "你好"), delivered);
	}

	@Test
	void deduplicatesPendingMessagesAndAllowsRetryAfterFailure() {
		List<Runnable> queue = new ArrayList<>();
		List<String> delivered = new ArrayList<>();
		ChatTranslationService service = new ChatTranslationService(queue::add, (Runnable task) -> task.run());
		AtomicInteger calls = new AtomicInteger();
		ChatTranslationService.Translator translator = (text, locale) -> {
			int call = calls.incrementAndGet();
			if (call == 1) {
				throw new IllegalStateException("network down");
			}
			return "译文";
		};

		service.submit("Hello", "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("Hello", "zh_cn", translator, translated -> delivered.add(translated));
		assertEquals(1, queue.size());
		assertTrue(delivered.isEmpty());

		queue.remove(0).run();
		assertTrue(delivered.isEmpty(), "failed translation must not be delivered");

		service.submit("Hello", "zh_cn", translator, translated -> delivered.add(translated));
		assertEquals(1, queue.size());
		queue.remove(0).run();
		assertEquals(List.of("译文"), delivered);
	}

	@Test
	void skipsEmptyDecorativeOverlongAndUnchangedTranslations() {
		AtomicInteger calls = new AtomicInteger();
		List<String> delivered = new ArrayList<>();
		ChatTranslationService service = new ChatTranslationService(Runnable::run, (Runnable task) -> task.run());
		ChatTranslationService.Translator translator = (text, locale) -> {
			calls.incrementAndGet();
			return text;
		};

		service.submit("", "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("   ", "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("====----", "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("x".repeat(ChatTranslationService.MAX_TEXT_LENGTH + 1), "zh_cn", translator, translated -> delivered.add(translated));
		service.submit("Hello", "zh_cn", translator, translated -> delivered.add(translated));

		assertEquals(1, calls.get());
		assertTrue(delivered.isEmpty());
	}

	@Test
	void passesTrimmedTextAndTrimsTranslation() {
		AtomicReference<String> seenText = new AtomicReference<>();
		List<String> delivered = new ArrayList<>();
		ChatTranslationService service = new ChatTranslationService(Runnable::run, (Runnable task) -> task.run());

		service.submit("  Hello there  ", "ja_jp", (text, locale) -> {
			seenText.set(text);
			assertEquals("ja_jp", locale);
			return "  こんにちは  ";
		}, translated -> delivered.add(translated));

		assertEquals("Hello there", seenText.get());
		assertEquals(List.of("こんにちは"), delivered);
	}
}
