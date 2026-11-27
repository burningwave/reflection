/*
 * This file is part of Burningwave Reflection.
 *
 * Author: Roberto Gentili
 *
 * Hosted at: https://github.com/burningwave/reflection
 *
 * --
 *
 * The MIT License (MIT)
 *
 * Copyright (c) 2022 Roberto Gentili
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without
 * limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
 * the Software, and to permit persons to whom the Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial
 * portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
 * LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO
 * EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN
 * AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE
 * OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.burningwave;

import org.burningwave.function.Function;
import org.burningwave.function.Handler;
import org.burningwave.function.ThrowingBiFunction;
import org.burningwave.function.ThrowingBiPredicate;
import org.burningwave.function.ThrowingPredicate;
import org.burningwave.function.ThrowingTriPredicate;
import org.burningwave.reflection.Constructors;

/**
 * A criteria made of conditions on elements, such as the members of a class: the test methods apply the conditions to
 * an element and return a {@link TestContext} that holds the result.
 * <p>
 * The first condition added becomes the predicate of the criteria; each following condition must be preceded by a call
 * to {@link #and()} or {@link #or()}, which sets how it combines with the previous ones, otherwise the method that adds
 * it throws an {@link Exception}, even though it does not declare it. The conditions are combined from left to right,
 * without precedence between the two operators. {@link #and(Criteria)} and {@link #or(Criteria)} combine two criteria
 * into a new one.
 *
 * @param <E> the type of the elements tested
 * @param <C> the type of the criteria
 * @param <T> the type of the test context
 */
@SuppressWarnings("unchecked")
public class Criteria<E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> {

	/**
	 * The logical operator that combines the next condition with the previous ones: {@link #and()} and {@link #or()}
	 * set it and adding a condition resets it.
	 */
	protected Function<ThrowingBiPredicate<T, E, ? extends Throwable>, ThrowingBiPredicate<T, E, ? extends Throwable>> logicalOperator;

	/**
	 * The conditions of this criteria combined in a single predicate, or {@code null} if there are no conditions.
	 */
	protected ThrowingBiPredicate<T, E, ? extends Throwable> predicate;

	/**
	 * Creates a criteria with a condition that also receives the test context.
	 *
	 * @param <E> the type of the elements tested
	 * @param <C> the type of the criteria
	 * @param <T> the type of the test context
	 * @param predicate the condition
	 * @return the new criteria
	 */
	public final static <E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> Criteria<E, C, T> of(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
		return new Criteria<E, C, T>().allThoseThatMatch(predicate);
	}

	/**
	 * Creates a criteria with a condition.
	 *
	 * @param <E> the type of the elements tested
	 * @param <C> the type of the criteria
	 * @param <T> the type of the test context
	 * @param predicate the condition
	 * @return the new criteria
	 */
	public final static <E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> Criteria<E, C, T> of(final ThrowingPredicate<E, ? extends Throwable> predicate) {
		return new Criteria<E, C, T>().allThoseThatMatch(predicate);
	}

	/**
	 * Adds a condition that also receives the test context.
	 *
	 * @param predicate the condition, which receives the test context and the element
	 * @return this criteria
	 */
	public C allThoseThatMatch(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			new ThrowingBiPredicate<T, E, Throwable>() {
				@Override
				public boolean test(final T context, final E entity) throws Throwable {
					return predicate.test(context, entity);
				}
			}
		);
		return (C)this;
	}

	/**
	 * Adds a condition.
	 *
	 * @param predicate the condition
	 * @return this criteria
	 */
	public C allThoseThatMatch(final ThrowingPredicate<E, ? extends Throwable> predicate) {
		return allThoseThatMatch(
			new ThrowingBiPredicate<T, E, Throwable>() {
				@Override
				public boolean test(final T context, final E entity) throws Throwable {
					return predicate.test(entity);
				}
			}
		) ;
	}

	/**
	 * Makes the next condition combine with the previous ones through a logical AND.
	 *
	 * @return this criteria
	 */
	public C and(){
		logicalOperator = new Function<ThrowingBiPredicate<T, E, ? extends Throwable>, ThrowingBiPredicate<T, E, ? extends Throwable>>() {
			@Override
			public ThrowingBiPredicate<T, E, ? extends Throwable> apply(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
				return Handler.and(Criteria.this.predicate, (ThrowingBiPredicate)predicate);
			}
		};
		return (C)this;
	}

	/**
	 * Creates a criteria that matches the elements matched by both this criteria and another one. Neither criteria
	 * changes.
	 *
	 * @param criteria the other criteria
	 * @return the new criteria
	 */
	public C and(final C criteria) {
		return logicOperation(
			this.createCopy(),
			criteria.createCopy(),
			new Function<
				ThrowingBiPredicate<T, E, ? extends Throwable>,
				Function<
					ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
					ThrowingBiPredicate<T, E, ? extends Throwable>
				>
			>() {
				@Override
				public Function<
					ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
					ThrowingBiPredicate<T, E, ? extends Throwable>
				> apply(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
					return new Function<
						ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
						ThrowingBiPredicate<T, E, ? extends Throwable>
					>() {
						@Override
						public ThrowingBiPredicate<T, E, ? extends Throwable> apply (
							final ThrowingBiPredicate<? super T, ? super E, ? extends Throwable> otherPredicate
						) {
							return Handler.and(predicate, (ThrowingBiPredicate)otherPredicate);
						}
					};
				}
			},
			newInstance()
		);
	}

	/**
	 * Makes the next condition combine with the previous ones through a logical OR.
	 *
	 * @return this criteria
	 */
	public C or(){
		logicalOperator = new Function<ThrowingBiPredicate<T, E, ? extends Throwable>, ThrowingBiPredicate<T, E, ? extends Throwable>>() {
			@Override
			public ThrowingBiPredicate<T, E, ? extends Throwable> apply(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
				return Handler.or(Criteria.this.predicate, (ThrowingBiPredicate) predicate);
			}
		};
		return (C)this;
	}

	/**
	 * Creates a criteria that matches the elements matched by this criteria or by another one. Neither criteria
	 * changes.
	 *
	 * @param criteria the other criteria
	 * @return the new criteria
	 */
	public C or(final C criteria) {
		return logicOperation(
			this.createCopy(),
			criteria.createCopy(),
			new Function<
				ThrowingBiPredicate<T, E, ? extends Throwable>,
				Function<
					ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
					ThrowingBiPredicate<T, E, ? extends Throwable>
				>
			>() {
				@Override
				public Function<
					ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
					ThrowingBiPredicate<T, E, ? extends Throwable>
				> apply(final ThrowingBiPredicate<T, E, ? extends Throwable> predicate) {
					return new Function<
						ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
						ThrowingBiPredicate<T, E, ? extends Throwable>
					>() {
						@Override
						public ThrowingBiPredicate<T, E, ? extends Throwable> apply (
							final ThrowingBiPredicate<? super T, ? super E, ? extends Throwable> otherPredicate
						) {
							return Handler.or(predicate, (ThrowingBiPredicate)otherPredicate);
						}
					};
				}
			},
			newInstance()
		);
	}

	/**
	 * Negates the conditions added so far.
	 *
	 * @return this criteria
	 */
	public C negate() {
		final ThrowingBiPredicate<T, E, ? extends Throwable> predicate = this.predicate;
		this.predicate = new ThrowingBiPredicate<T, E, Throwable>() {
			@Override
			public boolean test(final T context, final E entity) throws Throwable {
				return !predicate.test(context, entity);
			}
		};
		return (C)this;
	}

	/**
	 * Creates a copy of this criteria, with the same conditions.
	 *
	 * @return the copy
	 */
	public C createCopy() {
		final C copy = newInstance();
		copy.predicate = this.predicate;
		copy.logicalOperator = this.logicalOperator;
		return copy;
	}


	/**
	 * Returns the conditions of this criteria as a predicate, which is {@code false} for every element if there are no
	 * conditions.
	 *
	 * @return the predicate
	 */
	public ThrowingPredicate<E, ? extends Throwable> getPredicateOrFalsePredicateIfPredicateIsNull() {
		return getPredicate(createTestContext(), false);
	}

	/**
	 * Returns the conditions of this criteria as a predicate, which is {@code true} for every element if there are no
	 * conditions.
	 *
	 * @return the predicate
	 */
	public ThrowingPredicate<E, ? extends Throwable> getPredicateOrTruePredicateIfPredicateIsNull() {
		return getPredicate(createTestContext(), true);
	}

	/**
	 * Tells whether this criteria has no conditions.
	 *
	 * @return {@code true} if no condition has been added
	 */
	public boolean hasNoPredicate() {
		return this.predicate == null;
	}

	/**
	 * Tests an element: the result is {@code false} if the element is {@code null} or if this criteria has no
	 * conditions.
	 *
	 * @param entity the element to test
	 * @return the test context, whose {@link TestContext#getResult()} is the result
	 */
	public T testWithFalseResultForNullEntityOrFalseResultForNullPredicate(final E entity) {
		final T context = createTestContext();
		testWithFalseResultForNullEntityOrFalseResultForNullPredicate(context, entity);
		return context;
	}

	/**
	 * Tests an element: the result is {@code false} if the element is {@code null}, and {@code true} if this criteria
	 * has no conditions.
	 *
	 * @param entity the element to test
	 * @return the test context, whose {@link TestContext#getResult()} is the result
	 */
	public T testWithFalseResultForNullEntityOrTrueResultForNullPredicate(final E entity) {
		final T context = createTestContext();
		testWithFalseResultForNullEntityOrTrueResultForNullPredicate(context, entity);
		return context;
	}

	/**
	 * Tests an element: the result is {@code true} if the element is {@code null}, and {@code false} if this criteria
	 * has no conditions.
	 *
	 * @param entity the element to test
	 * @return the test context, whose {@link TestContext#getResult()} is the result
	 */
	public T testWithTrueResultForNullEntityOrFalseResultForNullPredicate(final E entity) {
		final T context = createTestContext();
		testWithTrueResultForNullEntityOrFalseResultForNullPredicate(context, entity);
		return context;
	}

	/**
	 * Tests an element: the result is {@code true} if the element is {@code null} or if this criteria has no
	 * conditions.
	 *
	 * @param entity the element to test
	 * @return the test context, whose {@link TestContext#getResult()} is the result
	 */
	public T testWithTrueResultForNullEntityOrTrueResultForNullPredicate(final E entity) {
		final T context = createTestContext();
		testWithTrueResultForNullEntityOrTrueResultForNullPredicate(context, entity);
		return context;
	}

	/**
	 * Combines a predicate with another one through the logical operator set by {@link #and()} or {@link #or()}, which
	 * is then reset.
	 *
	 * @param mainPredicate the predicate of this criteria
	 * @param otherPredicate the predicate to add
	 * @return the combined predicate
	 */
	protected ThrowingBiPredicate<T, E, ? extends Throwable> concat(
		final ThrowingBiPredicate<T, E, ? extends Throwable> mainPredicate,
		final ThrowingBiPredicate<T, E, ? extends Throwable> otherPredicate
	) {
		final ThrowingBiPredicate<T, E, ? extends Throwable> predicate = concat(mainPredicate, this.logicalOperator, otherPredicate);
		this.logicalOperator = null;
		return predicate;
	}

	/**
	 * Combines a predicate with another one through a logical operator: if one of them is {@code null}, it returns the
	 * other one, while if the operator is {@code null}, it throws an {@link Exception}, even though it does not declare
	 * it.
	 *
	 * @param <E> the type of the elements tested
	 * @param <C> the type of the criteria
	 * @param <T> the type of the test context
	 * @param mainPredicate the first predicate
	 * @param logicalOperator the function that combines the second predicate with the first one
	 * @param otherPredicate the second predicate
	 * @return the combined predicate
	 */
	protected <E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> ThrowingBiPredicate<T, E, ? extends Throwable> concat(
		final ThrowingBiPredicate<T, E, ? extends Throwable> mainPredicate,
		final Function<ThrowingBiPredicate<T, E, ? extends Throwable>, ThrowingBiPredicate<T, E, ? extends Throwable>> logicalOperator,
		final ThrowingBiPredicate<T, E, ? extends Throwable> otherPredicate
	) {
		if (otherPredicate != null) {
			if (mainPredicate != null) {
				return consumeLogicalOperator(otherPredicate, logicalOperator);
			}
			return otherPredicate;
		}
		return mainPredicate;
	}


	/**
	 * Creates the context of a test: the subclasses override it to return their own type of context.
	 *
	 * @return the new test context
	 */
	protected T createTestContext() {
		return (T)TestContext.<E, C, T>create((C)this);
	}

	/**
	 * Returns a new test context whose predicate holds the conditions of this criteria, or is {@code false} for every
	 * element if there are no conditions.
	 *
	 * @return the new test context
	 */
	protected T getContextWithFalsePredicateForNullPredicate() {
		final T context = createTestContext();
		getPredicate(context, false);
		return context;
	}

	/**
	 * Returns a new test context whose predicate holds the conditions of this criteria, or is {@code true} for every
	 * element if there are no conditions.
	 *
	 * @return the new test context
	 */
	protected T getContextWithTruePredicateForNullPredicate() {
		final T context = createTestContext();
		getPredicate(context, true);
		return context;
	}

	/**
	 * Returns a predicate that tests one by one the values extracted from an element, and is true as soon as one of
	 * them matches.
	 *
	 * @param <V> the type of the values
	 * @param valueSupplier the function that extracts the values from an element
	 * @param predicate the predicate, which receives the test context, the values and the index of the value to test
	 * @return the predicate
	 */
	protected <V> ThrowingBiPredicate<T, E, ? extends Throwable> getPredicateWrapper(
		final ThrowingBiFunction<T, E, V[], ? extends Throwable> valueSupplier,
		final ThrowingTriPredicate<T, V[], Integer, ? extends Throwable> predicate
	) {
		return getPredicateWrapper(
			new ThrowingBiPredicate<T, E, Throwable>() {
				@Override
				public boolean test(final T criteria, final E entity) throws Throwable {
					final V[] array = valueSupplier.apply(criteria, entity);
					boolean result = false;
					for (int i = 0; i < array.length; i++) {
						if (result = predicate.test(criteria, array, i)) {
							break;
						}
					}
					//logDebug("test for {} return {}", entity, result);
					return result;
				}
			}
		);
	}

	/**
	 * Combines the conditions of two criteria into a target criteria through a logical operator: the subclasses
	 * override it to combine their own state too.
	 *
	 * @param leftCriteria the left operand
	 * @param rightCriteria the right operand
	 * @param binaryOperator the function that combines two predicates
	 * @param targetCriteria the criteria that receives the result
	 * @return the target criteria
	 */
	protected C logicOperation(final C leftCriteria, final C rightCriteria,
		final Function<
			ThrowingBiPredicate<T, E, ? extends Throwable>,
			Function<
				ThrowingBiPredicate<? super T, ? super E, ? extends Throwable>,
				ThrowingBiPredicate<T, E, ? extends Throwable>
			>
		> binaryOperator,
		final C targetCriteria
	) {
		targetCriteria.predicate =
			leftCriteria.predicate != null?
				(rightCriteria.predicate != null?
					binaryOperator.apply(leftCriteria.predicate).apply(rightCriteria.predicate) :
					leftCriteria.predicate):
				rightCriteria.predicate;
		return targetCriteria;
	}

	/**
	 * Creates a new criteria of the same class as this one, without conditions, through
	 * {@link org.burningwave.reflection.Constructors#newInstanceOf(Class, Object...)}, so that its constructor does not
	 * need to be accessible.
	 *
	 * @return the new criteria
	 */
	protected C newInstance() {
		return (C)Constructors.INSTANCE.newInstanceOf(this.getClass());
	}

	@SuppressWarnings("hiding")
	<E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> ThrowingBiPredicate<T,E, ? extends Throwable> consumeLogicalOperator(
		final ThrowingBiPredicate<T, E, ? extends Throwable> input,
		final Function<
			ThrowingBiPredicate<T, E, ? extends Throwable>,
			ThrowingBiPredicate<T, E, ? extends Throwable>
		> logicalOperator
	) {
		if (logicalOperator != null) {
			return logicalOperator.apply(input);
		}
		return Throwables.INSTANCE.throwException(
			"A call to and/or method is necessary before calling {} at {}",
			Thread.currentThread().getStackTrace()[10].getMethodName(),
			Thread.currentThread().getStackTrace()[11]
		);
	}

	ThrowingBiPredicate<T, E, ? extends Throwable> getPredicateWrapper(
		final ThrowingBiPredicate<T, E, ? extends Throwable> function
	) {
		if (function != null) {
			return new ThrowingBiPredicate<T, E, Throwable>() {
				@Override
				public boolean test(final T criteria, final E entity) throws Throwable {
					return function.test(criteria, entity);
				}
			};
		}
		return null;
	}

	private ThrowingPredicate<E, ? extends Throwable> getPredicate(final T context, final boolean defaultResult) {
		return context.setPredicate(
			this.predicate != null?
				new ThrowingPredicate<E, Throwable>() {
					@Override
					public boolean test(final E entity) throws Throwable {
						return context.setEntity(entity).setResult(Criteria.this.predicate.test(
							context,
							entity
						)).getResult();
					}
				} :
			new ThrowingPredicate<E, Throwable>() {
				@Override
				public boolean test(final E entity) {
					return context.setEntity(entity).setResult(defaultResult).getResult();
				}
			}
		).getPredicate();
	}


	private boolean testWithFalseResultForNullEntityOrFalseResultForNullPredicate(final T context, final E entity) {
		if (entity != null) {
			try {
				return getPredicate(context, false).test(entity);
			} catch (final Throwable exc) {
				Throwables.INSTANCE.throwException(exc);
			}
		}
		return context.setEntity(entity).setResult(false).getResult();
	}


	private boolean testWithFalseResultForNullEntityOrTrueResultForNullPredicate(final T context, final E entity) {
		if (entity != null) {
			try {
				return getPredicate(context, true).test(entity);
			} catch (final Throwable exc) {
				Throwables.INSTANCE.throwException(exc);
			}
		}
		return context.setEntity(entity).setResult(false).getResult();
	}


	private boolean testWithTrueResultForNullEntityOrFalseResultForNullPredicate(final T context, final E entity) {
		if (entity != null) {
			try {
				return getPredicate(context, false).test(entity);
			} catch (final Throwable exc) {
				Throwables.INSTANCE.throwException(exc);
			}
		}
		return context.setEntity(entity).setResult(true).getResult();
	}

	private boolean testWithTrueResultForNullEntityOrTrueResultForNullPredicate(final T context, final E entity) {
		if (entity != null) {
			try {
				return getPredicate(context, true).test(entity);
			} catch (final Throwable exc) {
				Throwables.INSTANCE.throwException(exc);
			}
		}
		return context.setEntity(entity).setResult(true).getResult();
	}

	/**
	 * A criteria whose conditions are plain predicates on the elements, without test context. The conditions are
	 * combined as in {@link Criteria}.
	 *
	 * @param <E> the type of the elements tested
	 * @param <C> the type of the criteria
	 */
	public static class Simple<E, C extends Simple<E, C>> {

		/**
		 * The logical operator that combines the next condition with the previous ones: {@link #and()} and
		 * {@link #or()} set it and adding a condition resets it.
		 */
		protected Function<ThrowingPredicate<E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>> logicalOperator;
		/**
		 * The conditions of this criteria combined in a single predicate, or {@code null} if there are no conditions.
		 */
		protected ThrowingPredicate<E, ? extends Throwable> predicate;

		/**
		 * Adds a condition.
		 *
		 * @param predicate the condition
		 * @return this criteria
		 */
		public C allThoseThatMatch(final ThrowingPredicate<E, ? extends Throwable> predicate) {
			this.predicate = concat(
				this.predicate,
				new ThrowingPredicate<E,Throwable>() {
					@Override
					public boolean test(final E entity) throws Throwable {
						return predicate.test(entity);
					}
				}
			);
			return (C)this;
		}

		/**
		 * Makes the next condition combine with the previous ones through a logical AND.
		 *
		 * @return this criteria
		 */
		public C and(){
			logicalOperator = new Function<ThrowingPredicate<E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>>() {
				@Override
				public ThrowingPredicate<E, ? extends Throwable> apply(final ThrowingPredicate<E, ? extends Throwable> predicate) {
					return Handler.and(Simple.this.predicate, (ThrowingPredicate)predicate);
				}
			};
			return (C)this;
		}

		/**
		 * Creates a criteria that matches the elements matched by both this criteria and another one. Neither criteria
		 * changes.
		 *
		 * @param criteria the other criteria
		 * @return the new criteria
		 */
		public C and(final C criteria) {
			return logicOperation(this.createCopy(), criteria.createCopy(),
					new Function<ThrowingPredicate<E, ? extends Throwable>,
					Function<ThrowingPredicate<? super E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>>>() {
				@Override
				public Function<ThrowingPredicate<? super E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>> apply(final ThrowingPredicate<E, ? extends Throwable> predicate) {
					return new Function<
						ThrowingPredicate<? super E, ? extends Throwable>,
						ThrowingPredicate<E, ? extends Throwable>
					>() {
						@Override
						public ThrowingPredicate<E, ? extends Throwable> apply(
							final ThrowingPredicate<? super E, ? extends Throwable> otherPredicate
						) {
							return Handler.and(predicate, (ThrowingPredicate) otherPredicate);
						}

					};
				}
			}, newInstance());
		}

		/**
		 * Makes the next condition combine with the previous ones through a logical OR.
		 *
		 * @return this criteria
		 */
		public C or(){
			logicalOperator = new Function<ThrowingPredicate<E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>>() {
				@Override
				public ThrowingPredicate<E, ? extends Throwable> apply(final ThrowingPredicate<E, ? extends Throwable> predicate) {
					return Handler.or(Simple.this.predicate, (ThrowingPredicate)predicate);
				}
			};
			return (C)this;
		}

		/**
		 * Creates a criteria that matches the elements matched by this criteria or by another one. Neither criteria
		 * changes.
		 *
		 * @param criteria the other criteria
		 * @return the new criteria
		 */
		public C or(final C criteria) {
			return logicOperation(
				this.createCopy(), criteria.createCopy(),
				new Function<ThrowingPredicate<E, ? extends Throwable>, Function<ThrowingPredicate<? super E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>>>() {
					@Override
					public Function<ThrowingPredicate<? super E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>> apply(final ThrowingPredicate<E, ? extends Throwable> predicate) {
						return new Function<
							ThrowingPredicate<? super E, ? extends Throwable>,
							ThrowingPredicate<E, ? extends Throwable>
						>() {
							@Override
							public ThrowingPredicate<E, ? extends Throwable> apply(
								final ThrowingPredicate<? super E, ? extends Throwable> otherPredicate
							) {
								return Handler.or(predicate, (ThrowingPredicate)otherPredicate);
							}
						};
					}
				},
				newInstance()
			);
		}

		/**
		 * Negates the conditions added so far.
		 *
		 * @return this criteria
		 */
		public C negate() {
			final ThrowingPredicate<E, ? extends Throwable> predicate = this.predicate;
			this.predicate = new ThrowingPredicate<E, Throwable>() {

				@Override
				public boolean test(E entity) throws Throwable {
					return !predicate.test(entity);
				}

			};
			return (C)this;
		}

		/**
		 * Creates a copy of this criteria, with the same conditions.
		 *
		 * @return the copy
		 */
		public C createCopy() {
			final C copy = newInstance();
			copy.predicate = this.predicate;
			copy.logicalOperator = this.logicalOperator;
			return copy;
		}

		/**
		 * Returns the conditions of this criteria as a predicate, which is {@code false} for every element if there are
		 * no conditions.
		 *
		 * @return the predicate
		 */
		public ThrowingPredicate<E, ? extends Throwable> getPredicateOrFalsePredicateIfPredicateIsNull() {
			return getPredicate(false);
		}

		/**
		 * Returns the conditions of this criteria as a predicate, which is {@code true} for every element if there are
		 * no conditions.
		 *
		 * @return the predicate
		 */
		public ThrowingPredicate<E, ? extends Throwable> getPredicateOrTruePredicateIfPredicateIsNull() {
			return getPredicate(true);
		}

		/**
		 * Tells whether this criteria has no conditions.
		 *
		 * @return {@code true} if no condition has been added
		 */
		public boolean hasNoPredicate() {
			return this.predicate == null;
		}

		/**
		 * Tests an element: the result is {@code false} if the element is {@code null} or if this criteria has no
		 * conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithFalseResultForNullEntityOrFalseResultForNullPredicate(final E entity) {
			if (entity != null) {
				try {
					return getPredicateOrFalsePredicateIfPredicateIsNull().test(entity);
				} catch (final Throwable exc) {
					return Throwables.INSTANCE.throwException(exc);
				}
			}
			return false;
		}

		/**
		 * Tests an element: the result is {@code false} if the element is {@code null}, and {@code true} if this
		 * criteria has no conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithFalseResultForNullEntityOrTrueResultForNullPredicate(final E entity) {
			if (entity != null) {
				try {
					return getPredicateOrTruePredicateIfPredicateIsNull().test(entity);
				} catch (final Throwable exc) {
					return Throwables.INSTANCE.throwException(exc);
				}
			}
			return false;
		}

		/**
		 * Tests an element: the result is {@code false} if this criteria has no conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithFalseResultForNullPredicate(final E entity) {
			try {
				return getPredicateOrFalsePredicateIfPredicateIsNull().test(entity);
			} catch (final Throwable exc) {
				return Throwables.INSTANCE.throwException(exc);
			}
		}

		/**
		 * Tests an element: the result is {@code true} if the element is {@code null}, and {@code false} if this
		 * criteria has no conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithTrueResultForNullEntityOrFalseResultForNullPredicate(final E entity) {
			if (entity != null) {
				try {
					return getPredicateOrFalsePredicateIfPredicateIsNull().test(entity);
				} catch (final Throwable exc) {
					return Throwables.INSTANCE.throwException(exc);
				}
			}
			return true;
		}

		/**
		 * Tests an element: the result is {@code true} if the element is {@code null} or if this criteria has no
		 * conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithTrueResultForNullEntityOrTrueResultForNullPredicate(final E entity) {
			if (entity != null) {
				try {
					return getPredicateOrTruePredicateIfPredicateIsNull().test(entity);
				} catch (final Throwable exc) {
					return Throwables.INSTANCE.throwException(exc);
				}
			}
			return true;
		}

		/**
		 * Tests an element: the result is {@code true} if this criteria has no conditions.
		 *
		 * @param entity the element to test
		 * @return the result
		 */
		public boolean testWithTrueResultForNullPredicate(final E entity) {
			try {
				return getPredicateOrTruePredicateIfPredicateIsNull().test(entity);
			} catch (final Throwable exc) {
				return Throwables.INSTANCE.throwException(exc);
			}
		}


		/**
		 * Combines a predicate with another one through a logical operator: if one of them is {@code null}, it returns
		 * the other one, while if the operator is {@code null}, it throws an {@link Exception}, even though it does not
		 * declare it.
		 *
		 * @param <E> the type of the elements tested
		 * @param <C> the type of the criteria
		 * @param mainPredicate the first predicate
		 * @param logicalOperator the function that combines the second predicate with the first one
		 * @param otherPredicate the second predicate
		 * @return the combined predicate
		 */
		protected <E, C extends Simple<E, C>> ThrowingPredicate<E, ? extends Throwable> concat(
			final ThrowingPredicate<E, ? extends Throwable> mainPredicate,
			final Function<ThrowingPredicate<E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>> logicalOperator,
			final ThrowingPredicate<E, ? extends Throwable> otherPredicate
		) {
			if (otherPredicate != null) {
				if (mainPredicate != null) {
					return consumeLogicalOperator(otherPredicate, logicalOperator);
				}
				return otherPredicate;
			}
			return mainPredicate;
		}

		/**
		 * Combines a predicate with another one through the logical operator set by {@link #and()} or {@link #or()},
		 * which is then reset.
		 *
		 * @param mainPredicate the predicate of this criteria
		 * @param otherPredicate the predicate to add
		 * @return the combined predicate
		 */
		protected ThrowingPredicate<E, ? extends Throwable> concat(
			final ThrowingPredicate<E, ? extends Throwable> mainPredicate,
			final ThrowingPredicate<E, ? extends Throwable> otherPredicate
		) {
			final ThrowingPredicate<E, ? extends Throwable> predicate = concat(mainPredicate, this.logicalOperator, otherPredicate);
			this.logicalOperator = null;
			return predicate;
		}

		/**
		 * Returns a predicate that tests one by one the values extracted from an element, and is true as soon as one of
		 * them matches.
		 *
		 * @param <V> the type of the values
		 * @param valueSupplier the function that extracts the values from an element
		 * @param predicate the predicate, which receives the values and the index of the value to test
		 * @return the predicate
		 */
		protected <V> ThrowingPredicate<E, ? extends Throwable> getPredicateWrapper(
			final Function<E, V[]> valueSupplier,
			final ThrowingBiPredicate<V[], Integer, ? extends Throwable> predicate
		) {
			return getPredicateWrapper(new ThrowingPredicate<E, Throwable>() {
				@Override
				public boolean test(final E entity) throws Throwable {
					final V[] array = valueSupplier.apply(entity);
					boolean result = false;
					for (int i = 0; i < array.length; i++) {
						if (result = predicate.test(array, i)) {
							break;
						}
					}
					//logDebug("test for {} return {}", entity, result);
					return result;
				}
			});
		}

		/**
		 * Combines the conditions of two criteria into a target criteria through a logical operator: the subclasses
		 * override it to combine their own state too.
		 *
		 * @param leftCriteria the left operand
		 * @param rightCriteria the right operand
		 * @param binaryOperator the function that combines two predicates
		 * @param targetCriteria the criteria that receives the result
		 * @return the target criteria
		 */
		protected C logicOperation(final C leftCriteria, final C rightCriteria,
			final Function<ThrowingPredicate<E, ? extends Throwable>, Function<ThrowingPredicate< ? super E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>>> binaryOperator,
			final C targetCriteria
		) {
			targetCriteria.predicate =
				leftCriteria.predicate != null?
					(rightCriteria.predicate != null?
						binaryOperator.apply(leftCriteria.predicate).apply(rightCriteria.predicate) :
						leftCriteria.predicate):
					rightCriteria.predicate;
			return targetCriteria;
		}

		/**
		 * Creates a new criteria of the same class as this one, without conditions, through
		 * {@link org.burningwave.reflection.Constructors#newInstanceOf(Class, Object...)}, so that its constructor does
		 * not need to be accessible.
		 *
		 * @return the new criteria
		 */
		protected C newInstance() {
			return (C)Constructors.INSTANCE.newInstanceOf(this.getClass());
		}

		@SuppressWarnings("hiding")
		<E, C extends Simple<E, C>> ThrowingPredicate<E, ? extends Throwable> consumeLogicalOperator (
			final ThrowingPredicate<E, ? extends Throwable> input,
			final Function<ThrowingPredicate<E, ? extends Throwable>, ThrowingPredicate<E, ? extends Throwable>> logicalOperator
		) {
			if (logicalOperator != null) {
				return logicalOperator.apply(input);
			}
			return Throwables.INSTANCE.throwException(
				"A call to and/or method is necessary before calling {} at {}",
				Thread.currentThread().getStackTrace()[10].getMethodName(),
				Thread.currentThread().getStackTrace()[11]
			);
		}

		ThrowingPredicate<E, ? extends Throwable> getPredicateWrapper(
			final ThrowingPredicate<E, ? extends Throwable> function
		) {
			if (function != null) {
				return new ThrowingPredicate<E, Throwable>() {
					@Override
					public boolean test(final E entity) throws Throwable {
						return function.test(entity);
					}
				};
			}
			return null;
		}

		private ThrowingPredicate<E, ? extends Throwable> getPredicate(final boolean defaultResult) {
			return this.predicate != null?
				new ThrowingPredicate<E, Throwable>() {
					@Override
					public boolean test(final E entity) throws Throwable {
						return Simple.this.predicate.test(entity);
					}
				} :
				new ThrowingPredicate<E, Throwable>() {
					@Override
					public boolean test(final E entity) {
						return defaultResult;
					}
				};
		}
	}

	/**
	 * The context of a test of a criteria: it holds the criteria, the element tested, the predicate and the result.
	 *
	 * @param <E> the type of the elements tested
	 * @param <C> the type of the criteria
	 */
	public static class TestContext<E, C extends Criteria<E, C, ?>> extends Context {
		private enum Elements {
			ENTITY,
			PREDICATE,
			TEST_RESULT,
			THIS_CRITERIA
		}

		/**
		 * Creates the context of a test of a criteria.
		 *
		 * @param criteria the criteria
		 */
		protected TestContext(final C criteria) {
			super();
			put(Elements.THIS_CRITERIA, criteria);
		}

		/**
		 * Creates the context of a test of a criteria.
		 *
		 * @param <E> the type of the elements tested
		 * @param <C> the type of the criteria
		 * @param <T> the type of the test context
		 * @param criteria the criteria
		 * @return the new test context
		 */
		public static <E, C extends Criteria<E, C, T>, T extends Criteria.TestContext<E, C>> TestContext<E, C> create(final C criteria) {
			return new TestContext<>(criteria);
		}

		/**
		 * Returns the criteria tested.
		 *
		 * @return the criteria
		 */
		public C getCriteria() {
			return get(Elements.THIS_CRITERIA);
		}

		/**
		 * Returns the element tested.
		 *
		 * @return the element
		 */
		public E getEntity() {
			return get(Elements.ENTITY);
		}

		/**
		 * Returns the predicate that applies the conditions of the criteria.
		 *
		 * @return the predicate
		 */
		public ThrowingPredicate<E, ? extends Throwable> getPredicate() {
			return get(Elements.PREDICATE);
		}

		/**
		 * Returns the result of the test.
		 *
		 * @return the result, or {@code null} if the element has not been tested yet
		 */
		public Boolean getResult() {
			return super.get(Elements.TEST_RESULT);
		}

		<T extends Criteria.TestContext<E, C>> T setEntity(final E entity) {
			put(Elements.ENTITY, entity);
			return (T) this;
		}

		<T extends Criteria.TestContext<E, C>> T setPredicate(final ThrowingPredicate<E, ? extends Throwable> predicate) {
			put(Elements.PREDICATE, predicate);
			return (T)this;
		}

		<T extends Criteria.TestContext<E, C>> T setResult(final Boolean result) {
			put(Elements.TEST_RESULT, result);
			return (T) this;
		}
	}

}
