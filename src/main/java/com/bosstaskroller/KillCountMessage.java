package com.bosstaskroller;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.annotation.Nullable;
import lombok.Value;

/** A message such as "Your Duke Sucellus kill count is: 75." */
@Value
class KillCountMessage
{
	private static final Pattern TAGS = Pattern.compile("<[^>]*>|@[a-z0-9]{3}@");
	private static final Pattern PATTERN = Pattern.compile(
		"^Your (?<pre>completion count for |subdued |completed )?(?<boss>.+?) ?"
			+ "(?<post>(?:(?:kill|harvest|completion|success) )?(?:count )?)is: ?(?<kc>[0-9,]+)\\.?$");

	/** Lower case, without colons. */
	String boss;
	int count;

	@Nullable
	static KillCountMessage parse(String message)
	{
		Matcher m = PATTERN.matcher(TAGS.matcher(message).replaceAll("").trim());
		if (!m.matches() || (m.group("pre") == null && m.group("post").isEmpty()))
		{
			return null;
		}
		try
		{
			return new KillCountMessage(m.group("boss").replace(":", "").toLowerCase(),
				Integer.parseInt(m.group("kc").replace(",", "")));
		}
		catch (NumberFormatException e)
		{
			return null;
		}
	}
}
