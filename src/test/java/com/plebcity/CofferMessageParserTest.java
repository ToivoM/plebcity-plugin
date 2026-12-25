package com.plebcity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

public class CofferMessageParserTest
{
	@Test
	public void deposit()
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse("ToivoM has deposited 1,000,000 coins into the coffer.");
		assertEquals(CofferMessageParser.Type.DEPOSIT, e.getType());
		assertEquals("ToivoM", e.getPlayer());
		assertEquals(1_000_000L, e.getAmount());
	}

	@Test
	public void withdraw()
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse("ToivoM has withdrawn 1,000,000 coins from the coffer.");
		assertEquals(CofferMessageParser.Type.WITHDRAW, e.getType());
		assertEquals("ToivoM", e.getPlayer());
		assertEquals(1_000_000L, e.getAmount());
	}

	@Test
	public void nonBreakingSpaceInName()
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse("Pleb Man has deposited 250,000 coins into the coffer.");
		assertEquals(CofferMessageParser.Type.DEPOSIT, e.getType());
		assertEquals("Pleb Man", e.getPlayer());
		assertEquals(250_000L, e.getAmount());
	}

	@Test
	public void tagsAreRemoved()
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse("<col=ef1020>Pleb Man has withdrawn 5,000 coins from the coffer.</col>");
		assertEquals(CofferMessageParser.Type.WITHDRAW, e.getType());
		assertEquals("Pleb Man", e.getPlayer());
		assertEquals(5_000L, e.getAmount());
	}

	@Test
	public void clanNameAndTags()
	{
		String text = "Westfalen has deposited 1,000,000 coins into the coffer.";
		for (String message : new String[]{
			text,
			"[Plebcity] " + text,
			"<col=ef1020>" + text + "</col>",
			"[<col=0000ff>Plebcity</col>] <img=3><col=ef1020>" + text + "</col>",
			"[Plebcity]\u00a0" + text})
		{
			CofferMessageParser.CofferEvent e = CofferMessageParser.parse(message);
			assertEquals(message, CofferMessageParser.Type.DEPOSIT, e.getType());
			assertEquals(message, "Westfalen", e.getPlayer());
			assertEquals(message, 1_000_000L, e.getAmount());
		}
	}

	@Test
	public void amountAsParameter()
	{
		assertEvent(CofferMessageParser.Type.DEPOSIT, "ToivoM", 1_000_000L,
			"<int_0=1000000>ToivoM has deposited <int_0:spacer> coins into the coffer.");
		assertEvent(CofferMessageParser.Type.WITHDRAW, "ToivoM", 1_000_000L,
			"<int_0=1000000>ToivoM has withdrawn <int_0:spacer> coins from the coffer.");
	}

	@Test
	public void parameterWithoutFormatOrWithAnotherFormat()
	{
		assertEvent(CofferMessageParser.Type.DEPOSIT, "ToivoM", 5_000L,
			"<int_0=5000>ToivoM has deposited <int_0> coins into the coffer.");
		assertEvent(CofferMessageParser.Type.DEPOSIT, "ToivoM", 5_000L,
			"<int_0=5000>ToivoM has deposited <int_0:other> coins into the coffer.");
	}

	@Test
	public void severalParameters()
	{
		// The referenced parameter is used, not the first one.
		assertEvent(CofferMessageParser.Type.DEPOSIT, "ToivoM", 250_000L,
			"<int_0=7><int_1=250000>ToivoM has deposited <int_1:spacer> coins into the coffer.");
		assertEvent(CofferMessageParser.Type.WITHDRAW, "Pleb Man", 5_000L,
			"<str_0=Pleb\u00a0Man><int_0=5000><str_0> has withdrawn <int_0:spacer> coins from the coffer.");
	}

	@Test
	public void parameterWithNonBreakingSpaceClanNameAndTags()
	{
		assertEvent(CofferMessageParser.Type.DEPOSIT, "Pleb Man", 1_000_000L,
			"<int_0=1000000>Pleb\u00a0Man has deposited <int_0:spacer> coins into the coffer.");
		assertEvent(CofferMessageParser.Type.DEPOSIT, "Pleb Man", 1_000_000L,
			"<int_0=1000000>[Plebcity] <col=ef1020>Pleb\u00a0Man has deposited <int_0:spacer> coins into the coffer.</col>");
	}

	@Test
	public void unusableParametersAreNotRecognised()
	{
		// Negative, missing definition, another parameter defined, empty, not a number, name missing.
		assertNull(CofferMessageParser.parse("<int_0=-1000000>ToivoM has deposited <int_0:spacer> coins into the coffer."));
		assertNull(CofferMessageParser.parse("ToivoM has deposited <int_0:spacer> coins into the coffer."));
		assertNull(CofferMessageParser.parse("<int_1=1000000>ToivoM has deposited <int_0:spacer> coins into the coffer."));
		assertNull(CofferMessageParser.parse("<int_0=>ToivoM has deposited <int_0:spacer> coins into the coffer."));
		assertNull(CofferMessageParser.parse("<int_0=abc>ToivoM has deposited <int_0:spacer> coins into the coffer."));
		assertNull(CofferMessageParser.parse("<int_0=5>ToivoM<str_0> has deposited <int_0:spacer> coins into the coffer."));
	}

	private static void assertEvent(CofferMessageParser.Type type, String player, long amount, String message)
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse(message);
		assertEquals(message, type, e.getType());
		assertEquals(message, player, e.getPlayer());
		assertEquals(message, amount, e.getAmount());
	}

	@Test
	public void singleCoin()
	{
		CofferMessageParser.CofferEvent e = CofferMessageParser.parse("ToivoM has deposited 1 coin into the coffer.");
		assertEquals(1L, e.getAmount());
	}

	@Test
	public void nonMatching()
	{
		assertNull(CofferMessageParser.parse("ToivoM has joined the clan."));
		assertNull(CofferMessageParser.parse("ToivoM has deposited lots of coins into the coffer."));
		assertNull(CofferMessageParser.parse("ToivoM has deposited 1,000 coins into the coffer"));
		assertNull(CofferMessageParser.parse("ToivoM has deposited 0 coins into the coffer."));
		assertNull(CofferMessageParser.parse("ToivoM has deposited , coins into the coffer."));
		assertNull(CofferMessageParser.parse("ToivoM has deposited 99,999,999,999,999,999,999 coins into the coffer."));
		assertNull(CofferMessageParser.parse(null));
	}
}
