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


import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.stream.Collectors;

import org.burningwave.Classes;
import org.burningwave.Executor;
import org.burningwave.Throwables;


/**
 * Finds constructors and creates objects through them, also when they are not accessible. The constructors are searched
 * only in the given class, among the ones whose parameters accept the arguments, and made accessible; the found
 * constructors and their method handles are cached:
 * <pre>{@code
 * MyClass object = Constructors.INSTANCE.newInstanceOf(MyClass.class, "argument", 1);
 * }</pre>
 * A constructor with a variable arity parameter accepts its last arguments both as an array and as separate values.
 */
@SuppressWarnings("unchecked")
public class Constructors extends Members.Handler.OfExecutable<Constructor<?>, ConstructorCriteria>  {
	/**
	 * The instance of this class.
	 */
	public final static Constructors INSTANCE;

	static {
		INSTANCE = new Constructors();
	}

	private Constructors() {}

	/**
	 * Returns all the constructors of a class, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @return the constructors
	 */
	public Collection<Constructor<?>> findAllAndMakeThemAccessible(
		Class<?> targetClass
	) {
		Collection<Constructor<?>> members = Cache.INSTANCE.uniqueKeyForConstructors.getOrUploadIfAbsent(
				getCacheKey(targetClass, Members.ALL_FOR_CLASS), () -> {
				return findAllAndApply(
					ConstructorCriteria.withoutConsideringParentClasses(), targetClass, (member) ->
					setAccessible(member, true)
				);
			}
		);
		return members;
	}

	/**
	 * Returns the constructors of a class whose parameters accept arguments of the given types, made accessible: a
	 * {@code null} type matches any parameter and, without types, the constructors without parameters and the ones with
	 * only a variable arity parameter are returned. The result is cached.
	 *
	 * @param targetClass the class
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the constructors
	 */
	public Collection<Constructor<?>> findAllAndMakeThemAccessible(
		Class<?> targetClass,
		Class<?>... inputParameterTypesOrSubTypes
	) {
		String cacheKey = getCacheKey(targetClass, Members.ALL_FOR_CLASS + " by input parameters assignable from", inputParameterTypesOrSubTypes);
		return Cache.INSTANCE.uniqueKeyForConstructors.getOrUploadIfAbsent(cacheKey, () -> {
			ConstructorCriteria criteria = ConstructorCriteria.withoutConsideringParentClasses().parameterTypesAreAssignableFrom(inputParameterTypesOrSubTypes);
			if (inputParameterTypesOrSubTypes != null && inputParameterTypesOrSubTypes.length == 0) {
				criteria.or().parameter((parameters, idx) -> parameters.length == 1 && parameters[0].isVarArgs());
			}
			return findAllAndApply(
				criteria,
				targetClass,
				(member) ->
					setAccessible(member, true)
			);
		});
	}

	/**
	 * Returns a method handle for the constructor chosen as {@link #findFirstAndMakeItAccessible(Class, Class...)}
	 * does.
	 *
	 * @param targetClass the class
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method handle
	 */
	public MethodHandle findDirectHandle(Class<?> targetClass, Class<?>... inputParameterTypesOrSubTypes) {
		return findDirectHandleBox(targetClass, inputParameterTypesOrSubTypes).getHandler();
	}

	/**
	 * Returns the first constructor of a class whose parameters accept arguments of the given types, made accessible:
	 * if more constructors match, the first one whose parameter types are exactly the given ones, primitive types and
	 * their wrappers being equal, is preferred.
	 *
	 * @param targetClass the class
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the constructor, or {@code null} if no constructor matches
	 */
	public Constructor<?> findFirstAndMakeItAccessible(Class<?> targetClass, Class<?>... inputParameterTypesOrSubTypes) {
		Collection<Constructor<?>> members = findAllAndMakeThemAccessible(targetClass, inputParameterTypesOrSubTypes);
		if (members.size() == 1) {
			return members.stream().findFirst().get();
		} else if (members.size() > 1) {
			Collection<Constructor<?>> membersThatMatch = searchForExactMatch(members, inputParameterTypesOrSubTypes);
			if (!membersThatMatch.isEmpty()) {
				return membersThatMatch.stream().findFirst().get();
			}
			return members.stream().findFirst().get();
		}
		return null;
	}

	/**
	 * Returns the only constructor of a class whose parameters accept arguments of the given types, made accessible. If
	 * more constructors match, it returns the only one whose parameter types are exactly the given ones and, if there
	 * is not just one, it throws an {@link Exception}, even though it does not declare it.
	 *
	 * @param targetClass the class
	 * @param argumentTypes the types of the arguments
	 * @return the constructor, or {@code null} if no constructor matches
	 */
	public Constructor<?> findOneAndMakeItAccessible(Class<?> targetClass, Class<?>... argumentTypes) {
		Collection<Constructor<?>> members = findAllAndMakeThemAccessible(targetClass, argumentTypes);
		if (members.size() == 1) {
			return members.stream().findFirst().get();
		} else if (members.size() > 1) {
			Collection<Constructor<?>> membersThatMatch = searchForExactMatch(members, argumentTypes);
			if (membersThatMatch.size() == 1) {
				return membersThatMatch.stream().findFirst().get();
			}
			Throwables.INSTANCE.throwException(
				"Found more than one of constructor with argument types {} in {} class",
				String.join(", ", Arrays.asList(argumentTypes).stream().map(cls -> cls.getName()).collect(Collectors.toList())),
				targetClass.getName()
			);
		}
		return null;
	}

	/**
	 * Creates an object of a class through the constructor chosen by the types of the arguments as
	 * {@link #findFirstAndMakeItAccessible(Class, Class...)} does. The constructor is invoked through its method
	 * handle, see {@link #findDirectHandle(Class, Class...)}, and, if that fails, through
	 * {@link Facade#newInstance(Constructor, Object...)}. If there is no such constructor, this method throws an
	 * {@link Exception}, even though it does not declare it.
	 *
	 * @param <T> the type of the object
	 * @param targetClass the class
	 * @param arguments the arguments
	 * @return the new object
	 */
	public <T> T newInstanceOf(
		Class<?> targetClass,
		Object... arguments
	) {
		return Executor.getFirst(
			() -> {
				Class<?>[] argsType = Classes.INSTANCE.retrieveFrom(arguments);
				Members.Handler.OfExecutable.Box<Constructor<?>> methodHandleBox = findDirectHandleBox(targetClass, argsType);
				return Executor.get(() -> {
						Constructor<?> ctor = methodHandleBox.getExecutable();
						return (T)methodHandleBox.getHandler().invokeWithArguments(
							getFlatArgumentList(ctor, ArrayList::new, arguments)
						);
					}
				);
			}, () -> {
				Constructor<?> ctor = findFirstAndMakeItAccessible(targetClass, Classes.INSTANCE.retrieveFrom(arguments));
				if (ctor == null) {
					Throwables.INSTANCE.throwException("Constructor not found in {}", targetClass.getName());
				}
				return (T)Facade.INSTANCE.newInstance(
					ctor,
					getArgumentArray(
						ctor,
						this::getArgumentListWithArrayForVarArgs,
						ArrayList::new,
						arguments
					)
				);
			}
		);

	}

	@Override
	MethodHandle retrieveMethodHandle(MethodHandles.Lookup consulter, Constructor<?> constructor) throws NoSuchMethodException, IllegalAccessException {
		return consulter.findConstructor(
			constructor.getDeclaringClass(),
			MethodType.methodType(void.class, constructor.getParameterTypes())
		);
	}

	String retrieveNameForCaching(Class<?> cls) {
		return Classes.INSTANCE.retrieveSimpleName(cls.getName());
	}

	@Override
	String retrieveNameForCaching(Constructor<?> constructor) {
		return retrieveNameForCaching(constructor.getDeclaringClass());
	}

	private Members.Handler.OfExecutable.Box<Constructor<?>> findDirectHandleBox(Class<?> targetClass, Class<?>... inputParameterTypesOrSubTypes) {
		String nameForCaching = retrieveNameForCaching(targetClass);
		String cacheKey = getCacheKey(targetClass, "equals " + nameForCaching, inputParameterTypesOrSubTypes);
		Members.Handler.OfExecutable.Box<Constructor<?>> entry =
			(Box<Constructor<?>>)Cache.INSTANCE.uniqueKeyForExecutableAndMethodHandle.get(cacheKey);
		if (entry == null) {
			Constructor<?> ctor = findFirstAndMakeItAccessible(targetClass, inputParameterTypesOrSubTypes);
			entry = findDirectHandleBox(
				ctor, cacheKey
			);
		}
		return entry;
	}
}
