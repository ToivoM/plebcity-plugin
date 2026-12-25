package com.plebcity;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.Value;
import net.runelite.client.util.Text;

/**
 * Parses the clan coffer broadcast that the game sends to everyone in clan chat, e.g.
 * "ToivoM has deposited 1,000,000 coins into the coffer." Since December 2026 the amount comes as a
 * parameter: "<int_0=1000000>ToivoM has deposited <int_0:spacer> coins into the coffer."
 */
final class CofferMessageParser
{
	private static final Pattern DEPOSIT = Pattern.compile("^(.+) has deposited ([\\d,]+) coins? into the coffer\\.$");
	private static final Pattern WITHDRAW = Pattern.compile("^(.+) has withdrawn ([\\d,]+) coins? from the coffer\\.$");

	/** The chatbox shows "[Clan name] " before clan broadcasts; RSNs can't contain brackets. */
	private static final Pattern CLAN_PREFIX = Pattern.compile("^\\[[^\\]]*]\\s*");

	/** Defines a parameter, e.g. "<int_0=1000000>". */
	private static final Pattern PARAM_DEFINITION = Pattern.compile("<((?:int|str)_\\d+)=([^>]*)>");
	/** Shows a parameter, optionally with a format, e.g. "<int_0:spacer>" or "<int_0>". */
	private static final Pattern PARAM_REFERENCE = Pattern.compile("<((?:int|str)_\\d+)(?::[^>]*)?>");

	enum Type
	{
		DEPOSIT("deposit"),
		WITHDRAW("withdraw");

		final String apiName;

		Type(String apiName)
		{
			this.apiName = apiName;
		}
	}

	@Value
	static class CofferEvent
	{
		Type type;
		String player;
		long amount;
	}

	private CofferMessageParser()
	{
	}

	/** Removes tags and turns non-breaking spaces (common in RSNs) into normal spaces. */
	static String clean(String rawMessage)
	{
		return Text.removeTags(rawMessage).replace(' ', ' ').trim();
	}

	/**
	 * @return the parsed event, or null if the message is not a coffer deposit/withdrawal
	 */
	static CofferEvent parse(String rawMessage)
	{
		if (rawMessage == null)
		{
			return null;
		}
		// Before the tags are removed: the values are inside tags.
		String resolved = resolveParams(rawMessage);
		if (resolved == null)
		{
			return null;
		}
		String message = CLAN_PREFIX.matcher(clean(resolved)).replaceFirst("");
		CofferEvent event = match(DEPOSIT, Type.DEPOSIT, message);
		return event != null ? event : match(WITHDRAW, Type.WITHDRAW, message);
	}

	/**
	 * Replaces parameter references with their plain values and removes the definitions.
	 *
	 * @return the text, or null if it refers to a parameter that is not defined
	 */
	private static String resolveParams(String rawMessage)
	{
		Map<String, String> params = new HashMap<>();
		Matcher definition = PARAM_DEFINITION.matcher(rawMessage);
		while (definition.find())
		{
			params.put(definition.group(1), definition.group(2));
		}

		Matcher reference = PARAM_REFERENCE.matcher(definition.replaceAll(""));
		StringBuffer text = new StringBuffer();
		while (reference.find())
		{
			String value = params.get(reference.group(1));
			if (value == null)
			{
				return null;
			}
			reference.appendReplacement(text, Matcher.quoteReplacement(value));
		}
		return reference.appendTail(text).toString();
	}

	private static CofferEvent match(Pattern pattern, Type type, String message)
	{
		Matcher m = pattern.matcher(message);
		if (!m.matches())
		{
			return null;
		}
		String digits = m.group(2).replace(",", "");
		if (digits.isEmpty())
		{
			return null;
		}
		try
		{
			long amount = Long.parseLong(digits);
			return amount > 0 ? new CofferEvent(type, m.group(1).trim(), amount) : null;
		}
		catch (NumberFormatException e)
		{
			return null; // overflow
		}
	}
}
