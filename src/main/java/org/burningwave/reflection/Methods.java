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
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.burningwave.Classes;
import org.burningwave.Executor;
import org.burningwave.Strings;
import org.burningwave.Throwables;
import org.burningwave.ThrowingFunction;

/**
 * Finds methods and invokes them, also when they are not accessible. The methods that receive a method name search it
 * in the class of the target object, then in its interfaces and superclasses, among the methods whose parameters accept
 * the arguments, and make it accessible; the found methods and their method handles are cached:
 * <pre>{@code
 * String result = Methods.INSTANCE.invoke(object, "privateMethod", "argument");
 * Integer sum = Methods.INSTANCE.invokeStatic(Calculator.class, "sum", 1, 2);
 * }</pre>
 * A method with a variable arity parameter accepts its last arguments both as an array and as separate values.
 */
@SuppressWarnings("unchecked")
public class Methods extends Members.Handler.OfExecutable<Method, MethodCriteria> {

	/**
	 * The instance of this class.
	 */
	public final static Methods INSTANCE;

	static {
		INSTANCE = new Methods();
	}

	private Methods(){}

	/**
	 * Returns all the methods of a class and of its hierarchy, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @return the methods
	 */
	public Collection<Method> findAllAndMakeThemAccessible(
		Class<?> targetClass
	) {
		String cacheKey = getCacheKey(targetClass, Members.ALL_FOR_CLASS);
		Collection<Method> members = Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(
			cacheKey, () -> {
				return findAllAndMakeThemAccessible(
					MethodCriteria.forEntireClassHierarchy(), targetClass
				);
			}
		);
		return members;
	}

	/**
	 * Returns the methods with a given name, in a class and in its hierarchy, whose parameters accept arguments of the
	 * given types, made accessible: a {@code null} type matches any parameter and, without types, the methods without
	 * parameters and the ones with only a variable arity parameter are returned. The result is cached.
	 *
	 * @param targetClass the class
	 * @param methodName the name of the methods
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the methods
	 */
	public Collection<Method> findAllByExactNameAndMakeThemAccessible(
		Class<?> targetClass,
		String methodName,
		Class<?>... inputParameterTypesOrSubTypes
	) {
		return findAllByNamePredicateAndMakeThemAccessible(targetClass, "equals " + methodName, methodName::equals, inputParameterTypesOrSubTypes);
	}

	/**
	 * Returns the methods whose name matches a regular expression, in a class and in its hierarchy, whose parameters
	 * accept arguments of the given types, made accessible: the types are handled as
	 * {@link #findAllByExactNameAndMakeThemAccessible(Class, String, Class...)} does. The result is cached.
	 *
	 * @param targetClass the class
	 * @param regEx the regular expression
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the methods
	 */
	public Collection<Method> findAllByMatchedNameAndMakeThemAccessible(
		Class<?> targetClass,
		String regEx,
		Class<?>... inputParameterTypesOrSubTypes
	) {
		return findAllByNamePredicateAndMakeThemAccessible(
			targetClass, "match " + regEx,
			name -> name.matches(regEx),
			inputParameterTypesOrSubTypes
		);
	}

	/**
	 * Returns a method handle for the method chosen as {@link #findFirstAndMakeItAccessible(Class, String, Class...)}
	 * does. The method handle of an instance method invokes that very method, even if a subclass overrides it. If there
	 * is no such method, this method throws a {@link NoSuchMethodException}.
	 *
	 * @param targetClass the class
	 * @param methodName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method handle
	 */
	public MethodHandle findDirectHandle(Class<?> targetClass, String methodName, Class<?>... inputParameterTypesOrSubTypes) {
		return findDirectHandleBox(targetClass, methodName, inputParameterTypesOrSubTypes).getHandler();
	}

	/**
	 * Returns the first method with a given name, in a class and in its hierarchy, whose parameters accept arguments of
	 * the given types, made accessible: if more methods match, the first one whose parameter types are exactly the
	 * given ones, primitive types and their wrappers being equal, is preferred.
	 *
	 * @param targetClass the class
	 * @param memberName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method, or {@code null} if no method matches
	 */
	public Method findFirstAndMakeItAccessible(Class<?> targetClass, String memberName, Class<?>... inputParameterTypesOrSubTypes) {
		Collection<Method> members = findAllByExactNameAndMakeThemAccessible(targetClass, memberName, inputParameterTypesOrSubTypes);
		if (members.size() == 1) {
			return members.stream().findFirst().get();
		} else if (members.size() > 1) {
			Collection<Method> membersThatMatch = searchForExactMatch(members, inputParameterTypesOrSubTypes);
			if (!membersThatMatch.isEmpty()) {
				return membersThatMatch.stream().findFirst().get();
			}
			return members.stream().findFirst().get();
		}
		return null;
	}


	/**
	 * Returns the only method with a given name, in a class and in its hierarchy, whose parameters accept arguments of
	 * the given types, made accessible. If more methods match, it returns the only one whose parameter types are
	 * exactly the given ones and, if there is not just one, it throws an {@link IllegalArgumentException}.
	 *
	 * @param targetClass the class
	 * @param memberName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method, or {@code null} if no method matches
	 */
	public Method findOneAndMakeItAccessible(Class<?> targetClass, String memberName, Class<?>... inputParameterTypesOrSubTypes) {
		Collection<Method> members = findAllByExactNameAndMakeThemAccessible(targetClass, memberName, inputParameterTypesOrSubTypes);
		if (members.size() == 1) {
			return members.stream().findFirst().get();
		} else if (members.size() > 1) {
			Collection<Method> membersThatMatch = searchForExactMatch(members, inputParameterTypesOrSubTypes);
			if (membersThatMatch.size() == 1) {
				return membersThatMatch.stream().findFirst().get();
			}
			Throwables.INSTANCE.throwException(
				new IllegalArgumentException(
					Strings.INSTANCE.compile(
						"Found more than one of method named {} with argument types {} in {} hierarchy",
						memberName,
						String.join(", ", Arrays.asList(inputParameterTypesOrSubTypes).stream().map(cls -> cls.getName()).collect(Collectors.toList())),
						targetClass.getName()
					)
				)
			);
		}
		return null;
	}

	/**
	 * Invokes a method through {@link Facade#invoke(Object, Method, Object[])}.
	 *
	 * @param <T> the type of the result
	 * @param target the object, or {@code null} for a static method
	 * @param method the method
	 * @param params the arguments
	 * @return the value returned by the method
	 */
	public <T> T invoke(Object target, Method method, Object... params) {
		return Facade.INSTANCE.invoke(target, method, params);
	}

	/**
	 * Invokes a method of an object, chosen by name and by the types of the arguments as
	 * {@link #findFirstAndMakeItAccessible(Class, String, Class...)} does. The method is invoked through its method
	 * handle, see {@link #findDirectHandle(Class, String, Class...)}, and, if that fails, through
	 * {@link #invoke(Object, Method, Object...)}. If there is no such method, this method throws a
	 * {@link NoSuchMethodException}.
	 *
	 * @param <T> the type of the result
	 * @param target the object
	 * @param methodName the name of the method
	 * @param arguments the arguments
	 * @return the value returned by the method
	 */
	public <T> T invoke(Object target, String methodName, Object... arguments) {
		return Executor.getFirst(() ->
			(T)invokeDirect(
				Classes.INSTANCE.retrieveFrom(target),
				target, methodName, () -> {
					List<Object> argumentList = new ArrayList<>();
					argumentList.add(target);
					return argumentList;
				},
				arguments
			), () ->
				invoke(
					Classes.INSTANCE.retrieveFrom(target),
					null, methodName, method ->
						invoke(
							target, method, getArgumentArray(
							method,
							this::getArgumentListWithArrayForVarArgs,
							ArrayList::new,
							arguments
						)
					),
					arguments
				)
		);
	}

	/**
	 * Invokes a static method of a class, chosen by name and by the types of the arguments, as
	 * {@link #invoke(Object, String, Object...)} does.
	 *
	 * @param <T> the type of the result
	 * @param targetClass the class
	 * @param methodName the name of the method
	 * @param arguments the arguments
	 * @return the value returned by the method
	 */
	public 	<T> T invokeStatic(Class<?> targetClass, String methodName, Object... arguments) {
		return Executor.getFirst(
			() ->
				(T)invokeDirect(targetClass, null, methodName, ArrayList::new, arguments),
			() ->
				invoke(
					targetClass, null, methodName, method ->
						(T)invoke(null,
							method,
							getArgumentArray(
								method,
								this::getArgumentListWithArrayForVarArgs,
								ArrayList::new,
								arguments
							)
						),
					arguments
				)
		);
	}


	String createGetterMethodNameByFieldPath(String fieldPath) {
		String methodName =
			"get" + Strings.INSTANCE.capitalizeFirstCharacter(fieldPath);
		return methodName;
	}

	String createSetterMethodNameByFieldPath(String fieldPath) {
		String methodName =
			"set" + Strings.INSTANCE.capitalizeFirstCharacter(fieldPath);
		return methodName;
	}

	@Override
	MethodHandle retrieveMethodHandle(MethodHandles.Lookup consulter, Method method) throws java.lang.NoSuchMethodException, IllegalAccessException {
		Class<?> methodDeclaringClass = method.getDeclaringClass();
		return !Modifier.isStatic(method.getModifiers())?
			consulter.findSpecial(
				methodDeclaringClass, retrieveNameForCaching(method),
				MethodType.methodType(method.getReturnType(), method.getParameterTypes()),
				methodDeclaringClass
			):
			consulter.findStatic(
				methodDeclaringClass, retrieveNameForCaching(method),
				MethodType.methodType(method.getReturnType(), method.getParameterTypes())
			);
	}

	@Override
	String retrieveNameForCaching(Method method) {
		return method.getName();
	}

	private Collection<Method> findAllByNamePredicateAndMakeThemAccessible(
		Class<?> targetClass,
		String cacheKeyPrefix,
		Predicate<String> namePredicate,
		Class<?>... inputParameterTypesOrSubTypes
	) {
		String cacheKey = getCacheKey(targetClass, cacheKeyPrefix, inputParameterTypesOrSubTypes);
		return Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(cacheKey, () -> {
			MethodCriteria criteria = MethodCriteria.forEntireClassHierarchy()
				.name(namePredicate)
				.and().parameterTypesAreAssignableFrom(inputParameterTypesOrSubTypes);
			if (inputParameterTypesOrSubTypes != null && inputParameterTypesOrSubTypes.length == 0) {
				criteria = criteria.or(MethodCriteria.forEntireClassHierarchy().name(namePredicate).and().parameter((parameters, idx) -> parameters.length == 1 && parameters[0].isVarArgs()));
			}
			MethodCriteria finalCriteria = criteria;
			return Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(cacheKey, () ->
				findAllAndApply(
						finalCriteria, targetClass, (member) -> {
						setAccessible(member, true);
					}
				)
			);
		});
	}

	private Members.Handler.OfExecutable.Box<Method> findDirectHandleBox(Class<?> targetClass, String methodName, Class<?>... inputParameterTypesOrSubTypes) {
		String cacheKey = getCacheKey(targetClass, "equals " + methodName, inputParameterTypesOrSubTypes);
		Members.Handler.OfExecutable.Box<Method> entry =
			(Box<Method>)Cache.INSTANCE.uniqueKeyForExecutableAndMethodHandle.get(cacheKey);
		if (entry == null) {
			Method method = findFirstAndMakeItAccessible(targetClass, methodName, inputParameterTypesOrSubTypes);
			if (method == null) {
				Throwables.INSTANCE.throwException(
					new NoSuchMethodException(
						Strings.INSTANCE.compile(
							"Method {} not found in {} hierarchy", methodName, targetClass.getName()
						)
					)
				);
			}
			entry = findDirectHandleBox(
				method, cacheKey
			);
		}
		return entry;
	}

	private <T> T invoke(Class<?> targetClass, Object target, String methodName, ThrowingFunction<Method, T, Throwable> methodInvoker, Object... arguments) {
		return Executor.get(() -> {
			Method method = findFirstAndMakeItAccessible(targetClass, methodName, Classes.INSTANCE.retrieveFrom(arguments));
			if (method == null) {
				Throwables.INSTANCE.throwException(
					new NoSuchMethodException(
						Strings.INSTANCE.compile(
							"Method {} not found in {} hierarchy", methodName, targetClass.getName()
						)
					)
				);
			}
			return methodInvoker.apply(method);
		});
	}

	private <T> T invokeDirect(Class<?> targetClass, Object target, String methodName, Supplier<List<Object>> listSupplier,  Object... arguments) {
		Class<?>[] argsType = Classes.INSTANCE.retrieveFrom(arguments);
		Members.Handler.OfExecutable.Box<Method> methodHandleBox = findDirectHandleBox(targetClass, methodName, argsType);
		return Executor.get(() -> {
				Method method = methodHandleBox.getExecutable();
				List<Object> argumentList = getFlatArgumentList(method, listSupplier, arguments);
				return (T)methodHandleBox.getHandler().invokeWithArguments(argumentList);
			}
		);
	}

	/**
	 * Thrown when a method is not found: unlike {@link java.lang.NoSuchMethodException}, it is unchecked.
	 */
	public static class NoSuchMethodException extends RuntimeException {

		private static final long serialVersionUID = -2912826056405333039L;

		/**
		 * Creates the exception.
		 *
		 * @param message the detail message
		 */
		public NoSuchMethodException(String message) {
			super(message);
		}

	}

}
