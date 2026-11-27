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
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;


/**
 * A criteria that selects the fields of a class:
 * <pre>{@code
 * FieldCriteria criteria = FieldCriteria.forEntireClassHierarchy().name("value"::equals).and().type(String.class::equals);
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
	public static FieldCriteria byScanUpTo(BiPredicate<Class<?>, Class<?>> predicate) {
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
		return byScanUpTo((lastClassInHierarchy, currentScannedClass) -> {
            return lastClassInHierarchy.equals(currentScannedClass);
        });
	}

	/**
	 * Adds a condition on the type of the field.
	 *
	 * @param predicate the predicate, which receives the type of the field
	 * @return this criteria
	 */
	public FieldCriteria type(final Predicate<Class<?>> predicate) {
		this.predicate = concat(
			this.predicate,
			(context, member) -> predicate.test(member.getType())
		);
		return this;
	}


	@Override
	Function<Class<?>, Field[]> getMembersSupplierFunction() {
		return clazz -> {
			final String cacheKey = Constructors.INSTANCE.getCacheKey(clazz, Members.ALL_FOR_CLASS);
			return Cache.INSTANCE.uniqueKeyForFieldsArray.getOrUploadIfAbsent(
				cacheKey, () -> {
					return Facade.INSTANCE.getDeclaredFields(clazz);
				}
			);
		};
	}
}