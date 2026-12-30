package com.lianpayhub.service.storage;

import com.lianpayhub.common.error.BusinessException;
import com.lianpayhub.common.error.ErrorCode;
import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/** Validate the entire SVG before storage. Keep accepted files intact for animation and hashing. */
final class WebsiteSvgValidator {
    private static final String SVG = "http://www.w3.org/2000/svg";
    private static final String XLINK = "http://www.w3.org/1999/xlink";
    private static final Set<String> ELEMENTS = Set.of(
            "svg", "g", "defs", "symbol", "use", "title", "desc", "style", "switch",
            "path", "rect", "circle", "ellipse", "line", "polyline", "polygon", "text", "tspan", "textPath",
            "linearGradient", "radialGradient", "stop", "pattern", "clipPath", "mask", "marker",
            "filter", "feGaussianBlur", "feOffset", "feFlood", "feComposite", "feBlend", "feColorMatrix",
            "feMerge", "feMergeNode", "feDropShadow", "feComponentTransfer", "feFuncR", "feFuncG",
            "feFuncB", "feFuncA", "feTurbulence", "feDisplacementMap", "feMorphology",
            "animate", "animateTransform", "animateMotion", "mpath", "set");
    private static final Set<String> ANIMATED = Set.of(
            "x", "y", "x1", "x2", "y1", "y2", "cx", "cy", "r", "rx", "ry", "d", "points",
            "width", "height", "transform", "gradientTransform", "patternTransform", "opacity",
            "fill", "fill-opacity", "stroke", "stroke-width", "stroke-opacity", "stroke-dasharray",
            "stroke-dashoffset", "color", "offset", "stop-color", "stop-opacity", "visibility",
            "display", "stdDeviation", "baseFrequency", "scale", "dx", "dy", "values");
    private static final Pattern LOCAL_URL = Pattern.compile("(?i)url\\(\\s*['\"]?#[a-z0-9_.:-]+['\"]?\\s*\\)");
    private static final Pattern UNSAFE = Pattern.compile(
            "(?i)url\\s*\\(|@(?!(?:-webkit-)?keyframes\\b|media\\b)|image-set\\s*\\(|javascript:|/\\*|\\\\");
    private static final Pattern DIMENSION = Pattern.compile("([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)(px|%)?");

    static void validate(MultipartFile file, int maxDimension) {
        if (file.getSize() > 1024 * 1024) throw invalid("文件不能超过 1 MB");
        try (InputStream input = file.getInputStream()) {
            var factory = DocumentBuilderFactory.newDefaultNSInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setAttribute("jdk.xml.maxElementDepth", "64");
            factory.setAttribute("jdk.xml.elementAttributeLimit", "128");
            var parser = factory.newDocumentBuilder();
            parser.setErrorHandler(new DefaultHandler());
            var document = parser.parse(input);
            Element root = document.getDocumentElement();
            if (!"svg".equals(root.getLocalName()) || !"UTF-8".equalsIgnoreCase(document.getInputEncoding())
                    || (document.getXmlEncoding() != null && !"UTF-8".equalsIgnoreCase(document.getXmlEncoding())))
                throw invalid("请使用 UTF-8 编码的 SVG 图片");
            for (String name : Set.of("width", "height")) {
                if (!root.hasAttribute(name)) continue;
                var match = DIMENSION.matcher(root.getAttribute(name).trim());
                if (!match.matches() || Double.parseDouble(match.group(1)) > maxDimension)
                    throw invalid("宽高应为有效尺寸，可使用 viewBox、像素或百分比");
            }
            checkChildren(document);
        } catch (SAXException | IOException e) {
            throw invalid("文件解析失败，请检查格式并移除 DOCTYPE");
        } catch (ParserConfigurationException e) {
            throw new IllegalStateException("SVG parser unavailable", e);
        }
    }

    private static void checkChildren(Node parent) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node.getNodeType() == Node.PROCESSING_INSTRUCTION_NODE) throw invalid("不支持 XML 处理指令");
            if (!(node instanceof Element element)) continue;
            String tag = element.getLocalName();
            if (!SVG.equals(element.getNamespaceURI()) || !ELEMENTS.contains(tag))
                throw invalid("包含不支持的元素，请导出为纯 SVG");
            if (tag.equals("style")) checkValue(element.getTextContent());
            var attrs = element.getAttributes();
            for (int i = 0; i < attrs.getLength(); i++) {
                Node attr = attrs.item(i);
                String name = attr.getLocalName();
                String value = attr.getNodeValue();
                String ns = attr.getNamespaceURI();
                if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals(ns)) continue;
                if (ns != null && !(XLINK.equals(ns) && name.equals("href"))
                        && !(XMLConstants.XML_NS_URI.equals(ns) && name.equals("space")))
                    throw invalid("包含不支持的命名空间属性");
                if (name.regionMatches(true, 0, "on", 0, 2) || name.equals("src"))
                    throw invalid("不支持脚本和事件属性");
                if (name.equals("href") && !value.matches("#[a-zA-Z0-9_.:-]+"))
                    throw invalid("仅支持图片内部引用");
                if (name.equals("attributeName") && !ANIMATED.contains(value))
                    throw invalid("动画仅可修改图形属性");
                checkValue(value);
            }
            checkChildren(element);
        }
    }

    private static void checkValue(String value) {
        if (UNSAFE.matcher(LOCAL_URL.matcher(value).replaceAll("")).find())
            throw invalid("请使用自包含的样式和动画，不支持外部资源");
    }

    private static BusinessException invalid(String reason) {
        return new BusinessException(ErrorCode.BAD_REQUEST, "SVG " + reason);
    }
}
