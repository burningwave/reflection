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
/**
 * Finds the fields, the methods and the constructors of the classes, also the ones that are not accessible, reads
 * and writes the fields and invokes the methods and the constructors.
 * <p>
 * {@link Fields}, {@link Methods} and {@link Constructors} search the members by name and by the types of the
 * arguments, in a class and in its hierarchy, and cache what they find; {@link Members} searches them through criteria
 * such as {@link FieldCriteria}, {@link MethodCriteria} and {@link ConstructorCriteria}; {@link FieldAccessor} reads
 * and writes the fields through paths such as {@code "customer.addresses[0].city"}. All of them go through
 * {@link Facade}, which uses the JVM driver of ToolFactory, when it is enabled, and the reflection API.
 */
package org.burningwave.reflection;
