package com.bosstaskroller;

import java.util.Set;
import javax.annotation.Nullable;

/** Where tasks and settings live. RuneLite's config in the game, a fake in tests. */
interface TaskStore
{
	/** False until an account is known, since tasks are saved per account. */
	boolean isReady();

	@Nullable
	String loadState();

	void saveState(String json);

	/** Bosses that are left out of the roll, or null if never changed. */
	@Nullable
	Set<String> loadExcluded();

	void saveExcluded(Set<String> ids);

	/** Who owns which party, for all accounts. */
	@Nullable
	String loadOwners();

	void saveOwners(String json);

	/** Kinds of goals that can be rolled. */
	Set<GoalType> getGoals();

	void setGoal(GoalType goal, boolean on);

	TaskSize getSize();

	void setSize(TaskSize size);

	int getCustomMin();

	int getCustomMax();
}
