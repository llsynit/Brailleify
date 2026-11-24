/*
 *  Replacement for com.sun.org.apache.xpath.internal.XPathAPI, which is internal to the JDK and
 *  not accessible from Java 9 and later. Uses the standard javax.xml.xpath API with the JDK's
 *  built-in implementation. Same methods as the parts of the original that JODL uses.
 *
 *  This program is free software; you can redistribute it and/or modify it under the terms of
 *  the GNU Lesser General Public License as published by the Free Software Foundation; either
 *  version 3 of the License, or (at your option) any later version.
 */
package com.versusoft.packages.jodl;

import javax.xml.transform.TransformerException;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.w3c.dom.Node;

final class XPathAPI {

	private static final XPathFactory FACTORY = XPathFactory.newDefaultInstance();

	private XPathAPI() {
	}

	static Node selectSingleNode(Node context, String expression) throws TransformerException {
		return (Node)evaluate(context, expression, XPathConstants.NODE);
	}

	static Result eval(Node context, String expression) {
		return new Result(context, expression);
	}

	private static Object evaluate(Node context, String expression, javax.xml.namespace.QName type)
			throws TransformerException {
		try {
			return FACTORY.newXPath().evaluate(expression, context, type);
		} catch (XPathExpressionException e) {
			throw new TransformerException(e);
		}
	}

	/** The result of an XPath expression, converted on request like XPath's boolean() and string(). */
	static final class Result {
		private final Node context;
		private final String expression;

		private Result(Node context, String expression) {
			this.context = context;
			this.expression = expression;
		}

		boolean bool() throws TransformerException {
			return (Boolean)evaluate(context, expression, XPathConstants.BOOLEAN);
		}

		String str() throws TransformerException {
			return (String)evaluate(context, expression, XPathConstants.STRING);
		}
	}
}
