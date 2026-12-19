package com.bosstaskroller;

import net.runelite.client.RuneLite;
import net.runelite.client.externalplugins.ExternalPluginManager;

/** Starts RuneLite in developer mode with this plugin loaded: gradlew run */
public class BossTaskRollerPluginTest
{
	public static void main(String[] args) throws Exception
	{
		ExternalPluginManager.loadBuiltin(BossTaskRollerPlugin.class);
		RuneLite.main(args);
	}
}
