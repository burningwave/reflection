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

import java.lang.reflect.Field;

import org.burningwave.Criteria;
import org.burningwave.function.Supplier;
import org.burningwave.function.ThrowingBiPredicate;
import org.burningwave.function.ThrowingFunction;
import org.burningwave.function.ThrowingPredicate;


/**
 * A criteria that selects the fields of a class:
 * <pre>{@code
 * FieldCriteria criteria = FieldCriteria.forEntireClassHierarchy().name(new ThrowingPredicate<String, RuntimeException>() {
 *     public boolean test(String name) {
 *         return name.equals("value");
 *     }
 * });
 * Collection<Field> fields = Fields.INSTANCE.findAllAndMakeThemAccessible(criteria, MyClass.class);
 * }</pre>
 */
public class FieldCriteria extends MemberCriteria<
	Field, FieldCriteria, Criteria.TestContext<Field, FieldCriteria>
> {
	private FieldCriteria() {
		super();
	}

	/**
	 * Creates a criteria that stops scanning the hierarchy after the first class that matches a predicate.
	 *
	 * @param predicate the predicate, which receives the class where the search started and the class being scanned
	 * @return the new criteria
	 */
	public static FieldCriteria byScanUpTo(final ThrowingBiPredicate<Class<?>, Class<?>, ? extends Throwable> predicate) {
		return new FieldCriteria().scanUpTo(predicate);
	}

	/**
	 * Creates a criteria that scans the whole hierarchy of the class where the search starts, up to {@link Object}.
	 *
	 * @return the new criteria
	 */
	public static FieldCriteria forEntireClassHierarchy() {
		return new FieldCriteria();
	}

	/**
	 * Creates a criteria that does not scan the superclasses of the class where the search starts.
	 *
	 * @return the new criteria
	 */
	public static FieldCriteria withoutConsideringParentClasses() {
		return byScanUpTo(new ThrowingBiPredicate<Class<?>, Class<?>, Throwable>() {
			@Override
			public boolean test(final Class<?> lastClassInHierarchy, final Class<?> currentScannedClass) {
			    return lastClassInHierarchy.equals(currentScannedClass);
			}
		});
	}

	/**
	 * Adds a condition on the type of the field.
	 *
	 * @param predicate the predicate, which receives the type of the field
	 * @return this criteria
	 */
	public FieldCriteria type(final ThrowingPredicate<Class<?>, ? extends Throwable> predicate) {
		this.predicate = concat(
			this.predicate,
			new ThrowingBiPredicate<TestContext<Field, FieldCriteria>, Field, Throwable>() {
				@Override
				public boolean test(final TestContext<Field, FieldCriteria> context, final Field member) throws Throwable {
					return predicate.test(member.getType());
				}
			}
		);
		return this;
	}


	@Override
	ThrowingFunction<Class<?>, Field[], ? extends Throwable> getMembersSupplierFunction() {
		return new ThrowingFunction<Class<?>, Field[], Throwable>() {
			@Override
			public Field[] apply(final Class<?> clazz) throws Throwable {
				final String cacheKey = Methods.INSTANCE.getCacheKey(clazz, Members.ALL_FOR_CLASS);
				return Cache.INSTANCE.uniqueKeyForFieldsArray.getOrUploadIfAbsent(
					cacheKey, new Supplier<Field[]>() {
						@Override
						public Field[] get() {
							return Facade.INSTANCE.getDeclaredFields(clazz);
						}
					}
				);
			}
		};

	}
}