package com.plebcity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.After;
import org.junit.Test;

public class CofferReporterTest
{
	private static final String MESSAGE = "Westfalen has deposited 1,000,000 coins into the coffer.";
	private static final HttpUrl URL = HttpUrl.parse("http://localhost:8000/api/events/coffer");

	private final List<Request> requests = new CopyOnWriteArrayList<>();
	/** Answers every request itself, so nothing reaches the network. */
	private final OkHttpClient http = new OkHttpClient.Builder()
		.addInterceptor(chain ->
		{
			requests.add(chain.request());
			return new Response.Builder()
				.request(chain.request())
				.protocol(Protocol.HTTP_1_1)
				.code(200)
				.message("OK")
				.body(ResponseBody.create(MediaType.parse("application/json"), "{}"))
				.build();
		})
		.build();

	private boolean enabled = true;
	private String token = "secret";
	private HttpUrl url = URL;

	@After
	public void tearDown()
	{
		http.dispatcher().executorService().shutdownNow();
	}

	@Test
	public void recognisedMessageIsPosted() throws Exception
	{
		receive(ChatMessageType.CLAN_MESSAGE, MESSAGE);
		assertPosted();
	}

	@Test
	public void clanNameAndTagsArePosted() throws Exception
	{
		receive(ChatMessageType.CLAN_MESSAGE, "[Plebcity] <col=ef1020>" + MESSAGE + "</col>");
		assertPosted();
	}

	@Test
	public void amountAsParameterIsPosted() throws Exception
	{
		receive(ChatMessageType.CLAN_MESSAGE,
			"<int_0=1000000>Westfalen has deposited <int_0:spacer> coins into the coffer.");
		assertPosted();
	}

	@Test
	public void nothingIsSentWhenOff() throws Exception
	{
		enabled = false;
		receive(ChatMessageType.CLAN_MESSAGE, MESSAGE);
		assertTrue(requests.isEmpty());
	}

	@Test
	public void nothingIsSentWhenNotLinked() throws Exception
	{
		token = null;
		receive(ChatMessageType.CLAN_MESSAGE, MESSAGE);
		assertTrue(requests.isEmpty());
	}

	@Test
	public void nothingIsSentWhenUrlIsInvalid() throws Exception
	{
		url = null;
		receive(ChatMessageType.CLAN_MESSAGE, MESSAGE);
		assertTrue(requests.isEmpty());
	}

	@Test
	public void playersCannotFakeBroadcasts() throws Exception
	{
		receive(ChatMessageType.PUBLICCHAT, MESSAGE);
		receive(ChatMessageType.CLAN_CHAT, MESSAGE);
		assertTrue(requests.isEmpty());
	}

	@Test
	public void otherClanMessagesAreIgnored() throws Exception
	{
		receive(ChatMessageType.CLAN_MESSAGE, "Westfalen has joined the clan.");
		receive(ChatMessageType.CLAN_MESSAGE, "The coffer is empty.");
		receive(ChatMessageType.CLAN_MESSAGE, null);
		assertTrue(requests.isEmpty());
	}

	private void receive(ChatMessageType type, String message) throws Exception
	{
		ChatMessage event = new ChatMessage();
		event.setType(type);
		event.setMessage(message);
		new CofferReporter(http, new Gson(), () -> enabled, () -> token, () -> url).onChatMessage(event);
		// Let the enqueued call finish. No new calls are made after this.
		http.dispatcher().executorService().shutdown();
		assertTrue(http.dispatcher().executorService().awaitTermination(5, TimeUnit.SECONDS));
	}

	private void assertPosted() throws Exception
	{
		assertEquals(1, requests.size());
		Request request = requests.get(0);
		assertEquals("POST", request.method());
		assertEquals(URL, request.url());
		assertEquals("Bearer secret", request.header("Authorization"));
		Buffer buffer = new Buffer();
		request.body().writeTo(buffer);
		JsonObject body = new Gson().fromJson(buffer.readUtf8(), JsonObject.class);
		assertEquals("deposit", body.get("type").getAsString());
		assertEquals("Westfalen", body.get("player").getAsString());
		assertEquals(1_000_000L, body.get("amount").getAsLong());
		assertNotNull(body.get("clientTime"));
	}
}
