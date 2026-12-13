package com.zhi.common.utils.ip;

import java.net.InetAddress;
import java.net.UnknownHostException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.zhi.common.utils.ServletUtils;
import com.zhi.common.utils.StringUtils;

/**
 * 获取IP方法
 * 
 * @author ruoyi
 */
public class IpUtils
{
    private static final Logger log = LoggerFactory.getLogger(IpUtils.class);

    public final static String REGX_0_255 = "(25[0-5]|2[0-4]\\d|1\\d{2}|[1-9]\\d|\\d)";
    // 匹配 ip
    public final static String REGX_IP = "((" + REGX_0_255 + "\\.){3}" + REGX_0_255 + ")";
    public final static String REGX_IP_WILDCARD = "(((\\*\\.){3}\\*)|(" + REGX_0_255 + "(\\.\\*){3})|(" + REGX_0_255 + "\\." + REGX_0_255 + ")(\\.\\*){2}" + "|((" + REGX_0_255 + "\\.){3}\\*))";
    // 匹配网段
    public final static String REGX_IP_SEG = "(" + REGX_IP + "\\-" + REGX_IP + ")";

    /**
     * 获取客户端IP
     * 
     * @return IP地址
     */
    public static String getIpAddr()
    {
        return getIpAddr(ServletUtils.getRequest());
    }

    /**
     * 获取客户端IP
     * 
     * @param request 请求对象
     * @return IP地址
     */
    public static String getIpAddr(HttpServletRequest request)
    {
        if (request == null)
        {
            return "unknown";
        }

        String peer = normalizeIp(request.getRemoteAddr());
        if (StringUtils.isEmpty(peer))
        {
            return "unknown";
        }

        // 只有直连方是可信代理（回环/内网，例如同机 nginx、Docker 网络里的前端容器）时才采信转发头。
        // 否则任何客户端都能自带 X-Forwarded-For 伪造 IP，从而绕过限流、留言冷却与浏览去重。
        if (!isTrustedProxy(peer))
        {
            return peer;
        }

        String realIp = parseHeaderIp(request.getHeader("X-Real-IP"));
        if (realIp != null)
        {
            return realIp;
        }

        // X-Forwarded-For 可能形如 "客户端伪造值, 真实客户端"（代理以 append 方式写入），
        // 最右侧一跳才是可信代理写入的真实地址，因此从右往左取第一个合法 IP。
        String forwarded = parseForwardedFor(request.getHeader("X-Forwarded-For"));
        if (forwarded != null)
        {
            return forwarded;
        }

        for (String header : new String[] { "Proxy-Client-IP", "WL-Proxy-Client-IP" })
        {
            String value = parseHeaderIp(request.getHeader(header));
            if (value != null)
            {
                return value;
            }
        }

        return peer;
    }

    /**
     * 直连方是否为可信代理（回环地址或内网地址）
     *
     * @param ip 直连方地址
     * @return 结果
     */
    public static boolean isTrustedProxy(String ip)
    {
        String normalized = normalizeIp(ip);
        if (StringUtils.isEmpty(normalized))
        {
            return false;
        }
        return "127.0.0.1".equals(normalized) || internalIp(normalized) || ipv6LocalAddress(normalized);
    }

    /**
     * IPv6 本地地址判定：link-local（fe80::/10）与唯一本地地址（fc00::/7）。
     *
     * <p>回环 ::1 已在 {@link #normalizeIp} 归一成 127.0.0.1，不在这里处理。
     * fec0::/10（deprecated site-local，RFC 3879 已废弃）刻意不采信。</p>
     *
     * @param ip 已归一化的地址
     * @return 结果
     */
    private static boolean ipv6LocalAddress(String ip)
    {
        if (ip == null || ip.indexOf(':') < 0)
        {
            return false;
        }
        String value = ip.toLowerCase(java.util.Locale.ROOT);
        // link-local: fe80::/10 -> fe8 _ / fe9 _ / fea _ / feb _
        if (value.startsWith("fe8") || value.startsWith("fe9")
                || value.startsWith("fea") || value.startsWith("feb"))
        {
            return true;
        }
        // unique local: fc00::/7 -> fc _ / fd _
        return value.startsWith("fc") || value.startsWith("fd");
    }

    /** 统一 IPv6 回环与 IPv4 映射写法 */
    private static String normalizeIp(String ip)
    {
        if (ip == null)
        {
            return null;
        }
        String value = ip.trim();
        if (value.isEmpty())
        {
            return null;
        }
        if ("0:0:0:0:0:0:0:1".equals(value) || "::1".equals(value))
        {
            return "127.0.0.1";
        }
        if (value.regionMatches(true, 0, "::ffff:", 0, 7))
        {
            value = value.substring(7);
        }
        return value;
    }

    /** 解析单个地址形式的请求头，非法/占位值返回 null */
    private static String parseHeaderIp(String header)
    {
        String value = normalizeIp(header);
        if (value == null || "unknown".equalsIgnoreCase(value))
        {
            return null;
        }
        return isIpLiteral(value) ? value : null;
    }

    /** 从 X-Forwarded-For 中取最右侧的合法地址 */
    private static String parseForwardedFor(String header)
    {
        if (StringUtils.isEmpty(header))
        {
            return null;
        }
        String[] hops = header.split(",");
        for (int i = hops.length - 1; i >= 0; i--)
        {
            String hop = parseHeaderIp(hops[i]);
            if (hop != null)
            {
                return hop;
            }
        }
        return null;
    }

    /** 仅接受 IPv4 / IPv6 字面量，避免把任意字符串当作 IP 记入日志或限流键 */
    public static boolean isIpLiteral(String value)
    {
        if (StringUtils.isEmpty(value))
        {
            return false;
        }
        if (value.indexOf(':') >= 0)
        {
            return value.matches("[0-9a-fA-F:.]+") && value.indexOf(':') > 0;
        }
        return value.matches("(\\d{1,3}\\.){3}\\d{1,3}");
    }

    /**
     * 检查是否为内部IP地址
     * 
     * @param ip IP地址
     * @return 结果
     */
    public static boolean internalIp(String ip)
    {
        byte[] addr = textToNumericFormatV4(ip);
        if (addr == null) {
            return "127.0.0.1".equals(ip);
        }
        return internalIp(addr) || "127.0.0.1".equals(ip);
    }

    /**
     * 检查是否为内部IP地址
     * 
     * @param addr byte地址
     * @return 结果
     */
    private static boolean internalIp(byte[] addr)
    {
        if (StringUtils.isNull(addr) || addr.length < 2)
        {
            return true;
        }
        final byte b0 = addr[0];
        final byte b1 = addr[1];
        // 10.x.x.x/8
        final byte SECTION_1 = 0x0A;
        // 172.16.x.x/12
        final byte SECTION_2 = (byte) 0xAC;
        final byte SECTION_3 = (byte) 0x10;
        final byte SECTION_4 = (byte) 0x1F;
        // 192.168.x.x/16
        final byte SECTION_5 = (byte) 0xC0;
        final byte SECTION_6 = (byte) 0xA8;
        switch (b0)
        {
            case SECTION_1:
                return true;
            case SECTION_2:
                if (b1 >= SECTION_3 && b1 <= SECTION_4)
                {
                    return true;
                }
            case SECTION_5:
                switch (b1)
                {
                    case SECTION_6:
                        return true;
                }
            default:
                return false;
        }
    }

    /**
     * 将IPv4地址转换成字节
     * 
     * @param text IPv4地址
     * @return byte 字节
     */
    public static byte[] textToNumericFormatV4(String text)
    {
        if (text.length() == 0)
        {
            return null;
        }

        byte[] bytes = new byte[4];
        String[] elements = text.split("\\.", -1);
        try
        {
            long l;
            int i;
            switch (elements.length)
            {
                case 1:
                    l = Long.parseLong(elements[0]);
                    if ((l < 0L) || (l > 4294967295L))
                    {
                        return null;
                    }
                    bytes[0] = (byte) (int) (l >> 24 & 0xFF);
                    bytes[1] = (byte) (int) ((l & 0xFFFFFF) >> 16 & 0xFF);
                    bytes[2] = (byte) (int) ((l & 0xFFFF) >> 8 & 0xFF);
                    bytes[3] = (byte) (int) (l & 0xFF);
                    break;
                case 2:
                    l = Integer.parseInt(elements[0]);
                    if ((l < 0L) || (l > 255L))
                    {
                        return null;
                    }
                    bytes[0] = (byte) (int) (l & 0xFF);
                    l = Integer.parseInt(elements[1]);
                    if ((l < 0L) || (l > 16777215L))
                    {
                        return null;
                    }
                    bytes[1] = (byte) (int) (l >> 16 & 0xFF);
                    bytes[2] = (byte) (int) ((l & 0xFFFF) >> 8 & 0xFF);
                    bytes[3] = (byte) (int) (l & 0xFF);
                    break;
                case 3:
                    for (i = 0; i < 2; ++i)
                    {
                        l = Integer.parseInt(elements[i]);
                        if ((l < 0L) || (l > 255L))
                        {
                            return null;
                        }
                        bytes[i] = (byte) (int) (l & 0xFF);
                    }
                    l = Integer.parseInt(elements[2]);
                    if ((l < 0L) || (l > 65535L))
                    {
                        return null;
                    }
                    bytes[2] = (byte) (int) (l >> 8 & 0xFF);
                    bytes[3] = (byte) (int) (l & 0xFF);
                    break;
                case 4:
                    for (i = 0; i < 4; ++i)
                    {
                        l = Integer.parseInt(elements[i]);
                        if ((l < 0L) || (l > 255L))
                        {
                            return null;
                        }
                        bytes[i] = (byte) (int) (l & 0xFF);
                    }
                    break;
                default:
                    return null;
            }
        }
        catch (NumberFormatException e)
        {
            return null;
        }
        return bytes;
    }

    /**
     * 获取IP地址
     * 
     * @return 本地IP地址
     */
    public static String getHostIp()
    {
        try
        {
            return InetAddress.getLocalHost().getHostAddress();
        }
        catch (UnknownHostException e)
        {
            log.debug("无法获取本机IP地址", e);
        }
        return "127.0.0.1";
    }

    /**
     * 获取主机名
     * 
     * @return 本地主机名
     */
    public static String getHostName()
    {
        try
        {
            return InetAddress.getLocalHost().getHostName();
        }
        catch (UnknownHostException e)
        {
            log.debug("无法获取本机主机名", e);
        }
        return "未知";
    }

    /**
     * 从多级反向代理中获得第一个非unknown IP地址
     *
     * @param ip 获得的IP地址
     * @return 第一个非unknown IP地址
     */
    public static String getMultistageReverseProxyIp(String ip)
    {
        // 多级反向代理检测
        if (ip != null && ip.indexOf(",") > 0)
        {
            final String[] ips = ip.trim().split(",");
            for (String subIp : ips)
            {
                if (false == isUnknown(subIp))
                {
                    ip = subIp;
                    break;
                }
            }
        }
        return StringUtils.substring(ip, 0, 255);
    }

    /**
     * 检测给定字符串是否为未知，多用于检测HTTP请求相关
     *
     * @param checkString 被检测的字符串
     * @return 是否未知
     */
    public static boolean isUnknown(String checkString)
    {
        return StringUtils.isBlank(checkString) || "unknown".equalsIgnoreCase(checkString);
    }

    /**
     * 是否为IP
     */
    public static boolean isIP(String ip)
    {
        return StringUtils.isNotBlank(ip) && ip.matches(REGX_IP);
    }

    /**
     * 是否为IP，或 *为间隔的通配符地址
     */
    public static boolean isIpWildCard(String ip)
    {
        return StringUtils.isNotBlank(ip) && ip.matches(REGX_IP_WILDCARD);
    }

    /**
     * 检测参数是否在ip通配符里
     */
    public static boolean ipIsInWildCardNoCheck(String ipWildCard, String ip)
    {
        String[] s1 = ipWildCard.split("\\.");
        String[] s2 = ip.split("\\.");
        boolean isMatchedSeg = true;
        for (int i = 0; i < s1.length && !s1[i].equals("*"); i++)
        {
            if (!s1[i].equals(s2[i]))
            {
                isMatchedSeg = false;
                break;
            }
        }
        return isMatchedSeg;
    }

    /**
     * 是否为特定格式如:“10.10.10.1-10.10.10.99”的ip段字符串
     */
    public static boolean isIPSegment(String ipSeg)
    {
        return StringUtils.isNotBlank(ipSeg) && ipSeg.matches(REGX_IP_SEG);
    }

    /**
     * 判断ip是否在指定网段中
     */
    public static boolean ipIsInNetNoCheck(String iparea, String ip)
    {
        int idx = iparea.indexOf('-');
        String[] sips = iparea.substring(0, idx).split("\\.");
        String[] sipe = iparea.substring(idx + 1).split("\\.");
        String[] sipt = ip.split("\\.");
        long ips = 0L, ipe = 0L, ipt = 0L;
        for (int i = 0; i < 4; ++i)
        {
            ips = ips << 8 | Integer.parseInt(sips[i]);
            ipe = ipe << 8 | Integer.parseInt(sipe[i]);
            ipt = ipt << 8 | Integer.parseInt(sipt[i]);
        }
        if (ips > ipe)
        {
            long t = ips;
            ips = ipe;
            ipe = t;
        }
        return ips <= ipt && ipt <= ipe;
    }

    /**
     * 校验ip是否符合过滤串规则
     * 
     * @param filter 过滤IP列表,支持后缀'*'通配,支持网段如:`10.10.10.1-10.10.10.99`
     * @param ip 校验IP地址
     * @return boolean 结果
     */
    public static boolean isMatchedIp(String filter, String ip)
    {
        if (StringUtils.isEmpty(filter) || StringUtils.isEmpty(ip))
        {
            return false;
        }
        String[] ips = filter.split(";");
        for (String iStr : ips)
        {
            if (isIP(iStr) && iStr.equals(ip))
            {
                return true;
            }
            else if (isIpWildCard(iStr) && ipIsInWildCardNoCheck(iStr, ip))
            {
                return true;
            }
            else if (isIPSegment(iStr) && ipIsInNetNoCheck(iStr, ip))
            {
                return true;
            }
        }
        return false;
    }
}