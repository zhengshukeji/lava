/*
 * Copyright 2026 整数科技 (zhengshuyun.com)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhengshuyun.lava.core.net;

import org.jspecify.annotations.Nullable;

import java.net.Inet4Address;

/** 主机地址判断，不触发 DNS 查询。 */
public final class IpAddressUtils {
    private IpAddressUtils() {
    }

    /** 仅接受 localhost、IPv6 回环地址和标准点分十进制的 127.0.0.0/8 地址。 */
    public static boolean isLoopbackHost(@Nullable String host) {
        if ("localhost".equalsIgnoreCase(host) || "[::1]".equals(host) || "::1".equals(host)) {
            return true;
        }
        if (host == null || !host.startsWith("127.")) {
            return false;
        }
        try {
            // 排除以 127. 开头的域名以及不同客户端可能解释不同的缩写地址。
            return Inet4Address.ofLiteral(host).getHostAddress().equals(host);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
}
