package com.bosstaskroller;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public enum TaskSize
{
	QUICK("Quick"),
	NORMAL("Normal"),
	GRIND("Grind"),
	CUSTOM("Custom");

	private final String title;

	@Override
	public String toString()
	{
		return title;
	}
}
