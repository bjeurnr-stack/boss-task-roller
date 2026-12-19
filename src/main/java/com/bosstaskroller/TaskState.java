package com.bosstaskroller;

import java.util.ArrayList;
import java.util.List;
import lombok.Data;

/** Everything saved per account. */
@Data
class TaskState
{
	private Task current;
	/** Newest first. */
	private List<Task> finished = new ArrayList<>();
}
