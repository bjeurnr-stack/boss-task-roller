package com.bosstaskroller;

import lombok.AllArgsConstructor;
import lombok.Data;

/** An item received on a task, stacked over all kills. */
@Data
@AllArgsConstructor
class Drop
{
	private int id;
	private String name;
	private long quantity;
	/** Total value, using the price at the time of each kill. */
	private long value;
}
