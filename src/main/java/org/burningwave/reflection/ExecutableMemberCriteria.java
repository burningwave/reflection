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
package org.burningwave.reflection;

import java.lang.reflect.Member;
import java.util.Arrays;
import java.util.List;

import org.burningwave.Criteria;
import org.burningwave.Throwables;
import org.burningwave.function.ThrowingBiFunction;
import org.burningwave.function.ThrowingBiPredicate;
import org.burningwave.function.ThrowingPredicate;
import org.burningwave.function.ThrowingTriPredicate;

/**
 * The base class of the criteria that select methods and constructors, which adds conditions on their parameters.
 *
 * @param <E> the type of the methods or constructors
 * @param <C> the type of the criteria
 * @param <T> the type of the test context
 */
@SuppressWarnings("unchecked")
public abstract class ExecutableMemberCriteria<
	E extends Member,
	C extends ExecutableMemberCriteria<E, C, T>,
	T extends Criteria.TestContext<E, C>
> extends MemberCriteria<E, C, T> {

	/**
	 * Adds a condition that is true if at least one of the parameters matches a predicate.
	 *
	 * @param predicate the predicate, which receives the parameters and the index of the parameter to test
	 * @return this criteria
	 */
	public C parameter(final ThrowingBiPredicate<java.lang.reflect.Parameter[], Integer, ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			getPredicateWrapper(
				new ThrowingBiFunction<T, E, java.lang.reflect.Parameter[], Throwable>() {
					@Override
					public java.lang.reflect.Parameter[] apply(T testContext, E member) {
						return getParameters(member);
					}
				},
				new ThrowingTriPredicate<T, java.lang.reflect.Parameter[], Integer, Throwable>() {
					@Override
					public boolean test(T testContext, java.lang.reflect.Parameter[] parameters, Integer index) throws Throwable {
						return predicate.test(
							parameters,
							index
						);
					}
				}
			)
		);
		return (C)this;
	}

	/**
	 * Adds a condition that is true if at least one of the parameter types matches a predicate that also receives
	 * whether the member has a variable arity parameter. Unlike {@link #parameter(ThrowingBiPredicate)}, it does not
	 * use {@link java.lang.reflect.Parameter}, which does not exist in Java 7.
	 *
	 * @param predicate the predicate, which receives the types of the parameters, {@code true} if the last parameter is
	 * a variable arity parameter, and the index of the type to test
	 * @return this criteria
	 */
	public C parameter(final ThrowingTriPredicate<Class<?>[], Boolean, Integer, ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			getPredicateWrapper(
				new ThrowingBiFunction<T, E, Class<?>[], Throwable>() {
					@Override
					public Class<?>[] apply(T testContext, E member) {
						return getParameterTypes(member);
					}
				},
				new ThrowingTriPredicate<T, Class<?>[], Integer, Throwable>() {
					@Override
					public boolean test(T testContext, Class<?>[] array, Integer index) throws Throwable {
						return predicate.test(
							array,
							isVarArgs(testContext.getEntity()),
							index
						);
					}
				}
			)
		);
		return (C)this;
	}

	/**
	 * Adds a condition that is true if at least one of the parameter types matches a predicate.
	 *
	 * @param predicate the predicate, which receives the types of the parameters and the index of the type to test
	 * @return this criteria
	 */
	public C parameterType(final ThrowingBiPredicate<Class<?>[], Integer, ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			getPredicateWrapper(
				new ThrowingBiFunction<T, E, Class<?>[], Throwable>() {
					@Override
					public Class<?>[] apply(T testContext, E member) {
						return getParameterTypes(member);
					}
				},
				new ThrowingTriPredicate<T, Class<?>[], Integer, Throwable>() {
					@Override
					public boolean test(T testContext, Class<?>[] array, Integer index) throws Throwable {
						return predicate.test(array, index);
					}
				}
			)
		);
		return (C)this;
	}


	/**
	 * Adds a condition on the types of the parameters.
	 *
	 * @param predicate the predicate, which receives the types of the parameters
	 * @return this criteria
	 */
	public C parameterTypes(final ThrowingPredicate<Class<?>[], ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			new ThrowingBiPredicate<T, E, Throwable>() {
				@Override
				public boolean test(T testContext, E member) throws Throwable {
					return predicate.test(getParameterTypes(member));
				}
			}
		);
		return (C)this;
	}

	/**
	 * Adds a condition that is true if the parameters accept arguments of the given types, that is if each parameter
	 * type is the given type or a supertype of it; a {@code null} type matches any parameter and a variable arity
	 * parameter accepts any number of arguments of its component type. Without types, the condition selects the members
	 * without parameters.
	 *
	 * @param argumentsClasses the types of the arguments
	 * @return this criteria
	 */
	public C parameterTypesAreAssignableFrom(Class<?>... argumentsClasses) {
		return parameterTypesMatch(
			new ThrowingTriPredicate<List<Class<?>>, Class<?>[], Integer, Throwable>() {
				@Override
				public boolean test(List<Class<?>> argClasses, Class<?>[] paramTypes, Integer innerIdx) {
					return ((argClasses.get(innerIdx) == null) || Classes.INSTANCE.isAssignableFrom(paramTypes[innerIdx], argClasses.get(innerIdx)));
				}
			},
			argumentsClasses
		);
	}

	/**
	 * Adds a condition that is true if the parameters accept the given arguments, as
	 * {@link #parameterTypesAreAssignableFrom(Class...)} does with the types of the arguments.
	 *
	 * @param arguments the arguments
	 * @return this criteria
	 */
	public C parameterTypesAreAssignableFromTypesOf(Object... arguments) {
		return parameterTypesAreAssignableFrom(Classes.INSTANCE.retrieveFrom(arguments));
	}


	/**
	 * Adds a condition that is true if the types of the parameters are the given types, primitive types and their
	 * wrappers being equal; a {@code null} type matches any parameter.
	 *
	 * @param argumentsClasses the types of the parameters
	 * @return this criteria
	 */
	public C parameterTypesExactlyMatch(Class<?>... argumentsClasses) {
		return parameterTypesMatch(
			new ThrowingTriPredicate<List<Class<?>>, Class<?>[], Integer, Throwable>() {
				@Override
				public boolean test(List<Class<?>> argClasses, Class<?>[] paramTypes, Integer innerIdx) {
					return ((argClasses.get(innerIdx) == null) || Classes.INSTANCE.getClassOrWrapper(paramTypes[innerIdx]).equals(Classes.INSTANCE.getClassOrWrapper(argClasses.get(innerIdx))));
				}
			},
			argumentsClasses
		);
	}


	/**
	 * Adds a condition on the types of the given arguments: despite its name, it currently behaves as
	 * {@link #parameterTypesAreAssignableFromTypesOf(Object...)}, so the parameter types can also be supertypes of the
	 * types of the arguments.
	 *
	 * @param arguments the arguments
	 * @return this criteria
	 */
	public C parameterTypesExactlyMatchTypesOf(Object... arguments) {
		return parameterTypesAreAssignableFrom(Classes.INSTANCE.retrieveFrom(arguments));
	}

	private C parameterTypesMatch(
		final ThrowingTriPredicate<List<Class<?>>, Class<?>[], Integer, ? extends Throwable> predicate,
		Class<?>... arguments
	) {
		if (arguments == null) {
			arguments = new Class<?>[]{null};
		}
		Class<?>[] argumentsClasses = arguments;
		if ((argumentsClasses != null) && (argumentsClasses.length > 0)) {
			final List<Class<?>> argumentsClassesAsList = Arrays.asList(argumentsClasses);
			for (int i = 0; i < argumentsClasses.length; i++) {
				final int index = i;
				this.predicate = concat(
					this.predicate,
					new ThrowingBiPredicate<T, E, Throwable>() {
						@Override
						public boolean test(T context, E member) {
							Class<?>[] memberParameter = getParameterTypes(member);
							if ((memberParameter.length > 1) &&
								isVarArgs(member) &&
								((memberParameter.length - 1) > argumentsClassesAsList.size())
							) {
								return false;
							}
							Class<?>[] memberParameterTypes = Members.Handler.OfExecutable.retrieveParameterTypes(
								member,
								argumentsClassesAsList,
								getParameterTypes(member),
								isVarArgs(member)
							);
							if (argumentsClassesAsList.size() == memberParameterTypes.length) {
								try {
									return predicate.test(argumentsClassesAsList, memberParameterTypes, index);
								} catch (Throwable exc) {
									return Throwables.INSTANCE.throwException(exc);
								}
							} else {
								return false;
							}
						}
					}
				);
				if (index < (arguments.length - 1)) {
					and();
				}
			}
		} else {
			parameterTypes(
				new ThrowingPredicate<Class<?>[], Throwable>() {
					@Override
					public boolean test(Class<?>[] parameters) {
						return parameters.length == 0;
					}
				}
			);
		}
		return (C)this;
	}

	abstract java.lang.reflect.Parameter[] getParameters(Member member);

	abstract Class<?>[] getParameterTypes(Member member);

	abstract boolean isVarArgs(Member member);

}
