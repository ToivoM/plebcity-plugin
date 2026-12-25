package com.plebcity;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.events.ChatMessage;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Clan coffer reporting. Only the clan's own system broadcast (CLAN_MESSAGE) is reported; players' chat
 * messages are ignored. Only the parsed event (type, player, amount) is ever sent, and only when
 * "Report clan coffer events" is on and the account is linked; never the raw message.
 *
 * Coffer broadcasts are rare, so each one is logged at INFO with what was done about it.
 */
@Slf4j
@RequiredArgsConstructor
class CofferReporter
{
	private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

	private final OkHttpClient httpClient;
	private final Gson gson;
	private final BooleanSupplier enabled;
	private final Supplier<String> token;
	/** The endpoint, or null if the API URL setting is invalid. */
	private final Supplier<HttpUrl> url;

	void onChatMessage(ChatMessage event)
	{
		String message = event.getMessage();
		if (message == null || !message.contains("coffer"))
		{
			return;
		}

		CofferMessageParser.CofferEvent coffer = CofferMessageParser.parse(message);
		if (event.getType() != ChatMessageType.CLAN_MESSAGE)
		{
			if (coffer != null)
			{
				// Could be a player typing the same text, so log only the type.
				log.info("Plebcity coffer report not sent: message type is {}, not CLAN_MESSAGE", event.getType());
			}
			return;
		}
		if (coffer == null)
		{
			// In case Jagex changes the message format.
			log.info("Plebcity coffer report not sent: unrecognised clan message: {}", message);
			return;
		}

		log.info("Plebcity coffer message recognised: {} by {} of {}",
			coffer.getType().apiName, coffer.getPlayer(), coffer.getAmount());
		if (!enabled.getAsBoolean())
		{
			log.info("Plebcity coffer report not sent: 'Report clan coffer events' is off");
			return;
		}
		String currentToken = token.get();
		if (currentToken == null)
		{
			log.info("Plebcity coffer report not sent: account is not linked");
			return;
		}
		HttpUrl endpoint = url.get();
		if (endpoint == null)
		{
			log.info("Plebcity coffer report not sent: API URL is invalid");
			return;
		}
		send(coffer, currentToken, endpoint);
	}

	/** The reporter is identified by the token; the player who deposited may be someone else in the clan. */
	private void send(CofferMessageParser.CofferEvent coffer, String currentToken, HttpUrl endpoint)
	{
		Map<String, Object> body = new HashMap<>();
		body.put("type", coffer.getType().apiName);
		body.put("player", coffer.getPlayer());
		body.put("amount", coffer.getAmount());
		body.put("clientTime", System.currentTimeMillis());

		Request request = new Request.Builder()
			.url(endpoint)
			.header("Authorization", "Bearer " + currentToken)
			.post(RequestBody.create(JSON, gson.toJson(body)))
			.build();
		log.info("Plebcity sending coffer report to {}", endpoint);
		httpClient.newCall(request).enqueue(new Callback()
		{
			@Override
			public void onFailure(Call call, IOException e)
			{
				log.warn("Plebcity coffer report failed: {}", e.getMessage());
			}

			@Override
			public void onResponse(Call call, Response response)
			{
				try (Response r = response)
				{
					if (r.isSuccessful())
					{
						log.info("Plebcity coffer report accepted: HTTP {}", r.code());
					}
					else
					{
						log.warn("Plebcity coffer report rejected: HTTP {}", r.code());
					}
				}
			}
		});
	}
}
