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

import java.lang.reflect.Constructor;
import java.lang.reflect.Member;

import org.burningwave.Criteria;
import org.burningwave.function.Supplier;
import org.burningwave.function.ThrowingBiPredicate;
import org.burningwave.function.ThrowingFunction;

/**
 * A criteria that selects the constructors of a class: since the constructors are not inherited, the search usually
 * does not need to scan the superclasses.
 * <pre>{@code
 * ConstructorCriteria criteria = ConstructorCriteria.withoutConsideringParentClasses().parameterTypesAreAssignableFrom(String.class);
 * Collection<Constructor<?>> constructors = Constructors.INSTANCE.findAllAndMakeThemAccessible(criteria, MyClass.class);
 * }</pre>
 */
public class ConstructorCriteria extends ExecutableMemberCriteria<
	Constructor<?>, ConstructorCriteria, Criteria.TestContext<Constructor<?>, ConstructorCriteria>
> {
	private ConstructorCriteria() {
		super();
	}

	/**
	 * Creates a criteria that stops scanning the hierarchy after the first class that matches a predicate.
	 *
	 * @param predicate the predicate, which receives the class where the search started and the class being scanned
	 * @return the new criteria
	 */
	public static ConstructorCriteria byScanUpTo(final ThrowingBiPredicate<Class<?>, Class<?>, ? extends Throwable> predicate) {
		return new ConstructorCriteria().scanUpTo(predicate);
	}

	/**
	 * Creates a criteria that scans the whole hierarchy of the class where the search starts, up to {@link Object}.
	 *
	 * @return the new criteria
	 */
	public static ConstructorCriteria forEntireClassHierarchy() {
		return new ConstructorCriteria();
	}

	/**
	 * Creates a criteria that does not scan the superclasses of the class where the search starts.
	 *
	 * @return the new criteria
	 */
	public static ConstructorCriteria withoutConsideringParentClasses() {
		return byScanUpTo(new ThrowingBiPredicate<Class<?>, Class<?>, Throwable>() {
			@Override
			public boolean test(final Class<?> lastClassInHierarchy, final Class<?> currentScannedClass) {
			    return lastClassInHierarchy.equals(currentScannedClass);
			}
		});
	}

	@Override
	ThrowingFunction<Class<?>, Constructor<?>[], ? extends Throwable> getMembersSupplierFunction() {
		return new ThrowingFunction<Class<?>, Constructor<?>[], Throwable>() {
			@Override
			public Constructor<?>[] apply(final Class<?> clazz) throws Throwable {
				return Cache.INSTANCE.uniqueKeyForConstructorsArray.getOrUploadIfAbsent(
					Constructors.INSTANCE.getCacheKey(clazz, Members.ALL_FOR_CLASS), new Supplier<Constructor<?>[]>() {
						@Override
						public Constructor<?>[] get() {
							return Facade.INSTANCE.getDeclaredConstructors(clazz);
						}
					}
				);
			}
		};
	}

	@Override
	Class<?>[] getParameterTypes(Member member) {
		return ((Constructor<?>)member).getParameterTypes();
	}

	@Override
	boolean isVarArgs(Member member) {
		return ((Constructor<?>)member).isVarArgs();
	}

	@Override
	java.lang.reflect.Parameter[] getParameters(Member member) {
		return ((Constructor<?>)member).getParameters();
	}

}