/*
 * Copyright 2002-2015 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.web.servlet.view.xslt;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.Source;
import javax.xml.transform.stream.StreamSource;

import org.dom4j.Document;
import org.dom4j.Element;
import org.dom4j.io.SAXReader;

import org.junit.Test;

import org.springframework.context.ApplicationContextException;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.test.MockHttpServletRequest;
import org.springframework.mock.web.test.MockHttpServletResponse;
import org.springframework.util.FileCopyUtils;

import org.xml.sax.SAXException;

import static java.util.Collections.*;
import static org.junit.Assert.*;

/**
 * @author Rob Harrop
 * @author Juergen Hoeller
 * @author Sam Brannen
 */
public class XsltViewTests {

	private static final String HTML_OUTPUT = "/org/springframework/web/servlet/view/xslt/products.xsl";

	private final MockHttpServletRequest request = new MockHttpServletRequest();

	private final MockHttpServletResponse response = new MockHttpServletResponse();


	@Test(expected = IllegalArgumentException.class)
	public void withNoSource() throws Exception {
		final XsltView view = getXsltView(HTML_OUTPUT);
		view.render(emptyMap(), request, response);
	}

	@Test(expected = IllegalArgumentException.class)
	public void withoutUrl() throws Exception {
		final XsltView view = new XsltView();
		view.afterPropertiesSet();
	}

	@Test
	public void simpleTransformWithSource() throws Exception {
		Source source = new StreamSource(getProductDataResource().getInputStream());
		doTestWithModel(singletonMap("someKey", source));
	}

	@Test
	public void testSimpleTransformWithDocument() throws Exception {
		org.w3c.dom.Document document = getDomDocument();
		doTestWithModel(singletonMap("someKey", document));
	}

	@Test
	public void testSimpleTransformWithNode() throws Exception {
		org.w3c.dom.Document document = getDomDocument();
		doTestWithModel(singletonMap("someKey", document.getDocumentElement()));
	}

	@Test
	public void testSimpleTransformWithInputStream() throws Exception {
		doTestWithModel(singletonMap("someKey", getProductDataResource().getInputStream()));
	}

	@Test
	public void testSimpleTransformWithReader() throws Exception {
		doTestWithModel(singletonMap("someKey", new InputStreamReader(getProductDataResource().getInputStream())));
	}

	@Test
	public void testSimpleTransformWithResource() throws Exception {
		doTestWithModel(singletonMap("someKey", getProductDataResource()));
	}

	@Test
	public void testWithSourceKey() throws Exception {
		XsltView view = getXsltView(HTML_OUTPUT);
		view.setSourceKey("actualData");

		Map<String, Object> model = new HashMap<>();
		model.put("actualData", getProductDataResource());
		model.put("otherData", new ClassPathResource("dummyData.xsl", getClass()));

		view.render(model, this.request, this.response);
		assertHtmlOutput(this.response.getContentAsString());
	}

	@Test
	public void testContentTypeCarriedFromTemplate() throws Exception {
		XsltView view = getXsltView(HTML_OUTPUT);

		Source source = new StreamSource(getProductDataResource().getInputStream());
		view.render(singletonMap("someKey", source), this.request, this.response);
		assertTrue(this.response.getContentType().startsWith("text/html"));
		assertEquals("UTF-8", this.response.getCharacterEncoding());
	}

	@Test
	public void testModelParametersCarriedAcross() throws Exception {
		Map<String, Object> model = new HashMap<>();
		model.put("someKey", getProductDataResource());
		model.put("title", "Product List");
		doTestWithModel(model);
		assertTrue(this.response.getContentAsString().indexOf("Product List") > -1);
	}

	@Test
	public void testStaticAttributesCarriedAcross() throws Exception {
		XsltView view = getXsltView(HTML_OUTPUT);
		view.setSourceKey("actualData");
		view.addStaticAttribute("title", "Product List");

		Map<String, Object> model = new HashMap<>();
		model.put("actualData", getProductDataResource());
		model.put("otherData", new ClassPathResource("dummyData.xsl", getClass()));

		view.render(model, this.request, this.response);
		assertHtmlOutput(this.response.getContentAsString());
		assertTrue(this.response.getContentAsString().indexOf("Product List") > -1);

	}

	@Test
	public void invalidStylesheetLocation() {
		for (String location : new String[] {"file:products.xsl", "/file:products.xsl"}) {
			assertInvalidStylesheetLocation(location);
		}
	}

	@Test
	public void invalidStylesheetLocationWithFileUrl() throws Exception {
		File stylesheet = File.createTempFile("valid", ".xsl");
		try {
			FileCopyUtils.copy(new ClassPathResource("valid.xsl", getClass()).getInputStream(),
					new FileOutputStream(stylesheet));
			String location = stylesheet.toURI().toString();
			assertInvalidStylesheetLocation(location);
			assertInvalidStylesheetLocation("/" + location);
			assertInvalidStylesheetLocation(" //" + location);
			assertInvalidStylesheetLocation("/" + location.replace(":", "%3a"));
		}
		finally {
			stylesheet.delete();
		}
	}

	@Test
	public void invalidStylesheetLocationWithUrlPrefix() {
		String path = "org/springframework/web/servlet/view/xslt/products.xsl";
		assertInvalidStylesheetLocation("file:/tmp/products.xsl");
		assertInvalidStylesheetLocation("//file:/tmp/products.xsl");
		assertInvalidStylesheetLocation("/file%3a/tmp/products.xsl");
		assertInvalidStylesheetLocation("/url:/" + path);
		assertInvalidStylesheetLocation("http://localhost:1/" + path);
		assertInvalidStylesheetLocation("/http%3a//localhost:1/" + path);
	}

	@Test
	public void invalidStylesheetLocationWithTraversal() {
		String prefix = "/org/springframework/web/servlet/view/";
		assertInvalidStylesheetLocation(prefix + "../view/xslt/products.xsl");
		assertInvalidStylesheetLocation(prefix + "..\\view/xslt/products.xsl");
		assertInvalidStylesheetLocation(prefix + "%2e%2e/view/xslt/products.xsl");
		assertInvalidStylesheetLocation(prefix + "%2e%2e%5cview/xslt/products.xsl");
		assertInvalidStylesheetLocation(prefix + "%252e%252e/view/xslt/products.xsl");
	}

	@Test
	public void invalidClasspathStylesheetLocationWithTraversal() {
		assertInvalidStylesheetLocation("classpath:org/springframework/web/servlet/view/../view/xslt/products.xsl");
	}

	@Test
	public void webInfAndMetaInfStylesheetLocationAccepted() {
		// Documented locations such as "/WEB-INF/xsl/" pass the check and are then looked up.
		for (String location : new String[] {"/WEB-INF/xsl/products.xsl", "/web-inf/views/products.xsl",
				"META-INF/resources/products.xsl", "/Meta-Inf/products.xsl", "/%57EB-INF/xsl/products.xsl"}) {
			try {
				getXsltView(location);
				fail("Expected ApplicationContextException for missing stylesheet '" + location + "'");
			}
			catch (ApplicationContextException ex) {
				assertTrue("Unexpected message for '" + location + "': " + ex.getMessage(),
						ex.getMessage().startsWith("Can't load XSLT stylesheet"));
			}
		}
	}

	@Test
	public void classpathStylesheetLocationAccepted() {
		assertNotNull(getXsltView("classpath:org/springframework/web/servlet/view/xslt/products.xsl"));
		assertNotNull(getXsltView("classpath:/org/springframework/web/servlet/view/xslt/products.xsl"));
	}

	private void assertInvalidStylesheetLocation(String location) {
		try {
			getXsltView(location);
			fail("Expected ApplicationContextException for stylesheet location '" + location + "'");
		}
		catch (ApplicationContextException ex) {
			assertTrue("Unexpected message for '" + location + "': " + ex.getMessage(),
					ex.getMessage().startsWith("Invalid XSLT stylesheet location"));
		}
	}

	private org.w3c.dom.Document getDomDocument() throws ParserConfigurationException, SAXException, IOException {
		DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
		DocumentBuilder builder = dbf.newDocumentBuilder();
		org.w3c.dom.Document document = builder.parse(getProductDataResource().getInputStream());
		return document;
	}

	private void doTestWithModel(Map<String, Object> model) throws Exception {
		XsltView view = getXsltView(HTML_OUTPUT);
		view.render(model, this.request, this.response);
		assertHtmlOutput(this.response.getContentAsString());
	}

	@SuppressWarnings("rawtypes")
	private void assertHtmlOutput(String output) throws Exception {
		SAXReader reader = new SAXReader();
		Document document = reader.read(new StringReader(output));
		List nodes = document.getRootElement().selectNodes("/html/body/table/tr");

		Element tr1 = (Element) nodes.get(0);
		assertRowElement(tr1, "1", "Whatsit", "12.99");
		Element tr2 = (Element) nodes.get(1);
		assertRowElement(tr2, "2", "Thingy", "13.99");
		Element tr3 = (Element) nodes.get(2);
		assertRowElement(tr3, "3", "Gizmo", "14.99");
		Element tr4 = (Element) nodes.get(3);
		assertRowElement(tr4, "4", "Cranktoggle", "11.99");
	}

	private void assertRowElement(Element elem, String id, String name, String price) {
		Element idElem = (Element) elem.elements().get(0);
		Element nameElem = (Element) elem.elements().get(1);
		Element priceElem = (Element) elem.elements().get(2);

		assertEquals("ID incorrect.", id, idElem.getText());
		assertEquals("Name incorrect.", name, nameElem.getText());
		assertEquals("Price incorrect.", price, priceElem.getText());
	}

	private XsltView getXsltView(String templatePath) {
		XsltView view = new XsltView();
		view.setUrl(templatePath);
		view.setApplicationContext(new StaticApplicationContext());
		view.initApplicationContext();
		return view;
	}

	private Resource getProductDataResource() {
		return new ClassPathResource("productData.xml", getClass());
	}

}
