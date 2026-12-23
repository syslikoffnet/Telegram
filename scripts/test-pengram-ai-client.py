#!/usr/bin/env python3
"""AI client streaming fixes: byte cap no longer kills long answers, overflow
keeps the partial text, JSON null content never becomes the word 'null',
requests are cancellable, images ride as content parts."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
java = root / 'TMessagesProj/src/main/java/org/telegram'
client = (java / 'messenger/PengramAIClient.java').read_text()
sheet = (java / 'ui/Components/PengramAISheet.java').read_text()
security = (java / 'messenger/PengramAITransport.java').read_text() if (java / 'messenger/PengramAITransport.java').exists() else ''

# stream has its own multi-megabyte byte budget; plain read() keeps the old cap
assert 'MAX_STREAM_BYTES = 8 * 1024 * 1024' in client
assert 'bounded(stream, MAX_STREAM_BYTES)' in client
assert 'bounded(stream, MAX_RESPONSE_BYTES)' in client  # ordinary read unchanged

# overflow is a flag, not an exception swallowed by the chunk catch
assert 'overflow = true;' in client and 'break outer;' in client
assert 'listener.onPartial(partial, errorText)' in client
assert 'default void onPartial(String text, String error)' in client

# JSON null content never surfaces as the word null
assert 'content == JSONObject.NULL' in client
assert 'contentText(Object content)' in client
assert 'contentText(delta.opt("content"))' in client
assert 'contentText(message.opt("content"))' in client
assert '!err.isNull("message")' in client and 'o.isNull("message")' in client

# cancellation plumbing end to end
assert 'public interface Cancellable' in client
assert 'public static Cancellable ask(' in client
assert 'state.cancelled.set(true)' in client
assert 'connection.disconnect()' in client
assert 'currentRequest = PengramAIClient.ask(' in sheet
assert 'setOnDismissListener' in sheet and 'currentRequest.cancel()' in sheet

# sheet never erases an answer it already showed
assert 'answer.setLength(0);\n                        answerView.setText(message)' not in sheet
assert 'public void onPartial(String text, String error)' in sheet

# images ride as OpenAI-style content parts; request size stays bounded
assert 'public final List<String> images;' in client
assert '"image_url"' in client and '"type", "text"' in client
assert 'MAX_REQUEST_BYTES = 8 * 1024 * 1024' in client and 'AI request too large' in client

# stream-unsupported providers get one plain retry on HTTP 400
assert 'code == 400 && !retriedPlain' in client

# kept guards: safe endpoint, no redirects, loopback rewrite
assert 'isSafeEndpoint(endpoint)' in client
assert 'setInstanceFollowRedirects(false)' in client
assert '"127.0.0.1"' in client

print('Pengram AI client (stream caps, partial-on-error, null-safety, cancel, images): OK')
