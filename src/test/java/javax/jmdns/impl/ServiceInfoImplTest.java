/*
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
package javax.jmdns.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.DatagramPacket;

import javax.jmdns.impl.constants.DNSRecordClass;

import static org.junit.jupiter.api.Assertions.*;

/**
 * @author stefan eicher
 */
class ServiceInfoImplTest {

    @BeforeEach
    public void before() throws IOException {
        jmDNS = new JmDNSImpl(null, null);
    }

    @AfterEach
    public void after() {
        if (jmDNS != null) jmDNS.close();
    }

    private JmDNSImpl jmDNS;

    @Test
    void testGetInet4Addresses() throws Exception {
        byte[] buf = readFile("a_record_before_srv.bin");
        DNSIncoming msg = new DNSIncoming(new DatagramPacket(buf, buf.length));
        ServiceInfoImpl serviceInfo = new ServiceInfoImpl(
                "_ibisip_http._tcp.local.",
                "DeviceManagementService",
                "",
                -1,
                -1,
                -1,
                true,
                new byte[]{});
        jmDNS.addListener(serviceInfo, null);
        jmDNS.handleResponse(msg);

        //Assure init values are overwritten and that
        assertEquals("DIST500_7-F07_OC030_05_03941.local.", serviceInfo.getServer());
        assertEquals(5000, serviceInfo.getPort());
        assertEquals(0, serviceInfo.getWeight());
        assertEquals(0, serviceInfo.getPriority());
        assertTrue(serviceInfo.isPersistent());

        // ... the ip address is set
        assertEquals(1, serviceInfo.getInet4Addresses().length);
        assertArrayEquals(serviceInfo.getInet4Addresses()[0].getAddress(), new  byte[]{(byte) 192, (byte) 168,88, (byte) 236});
    }

    private byte[] readFile(String fileName) throws IOException {
        File file = new File(this.getClass().getResource(fileName).getFile());

        FileInputStream fileInputStream;
        byte[] buf = new byte[(int) file.length()];

        //convert file into array of bytes
        fileInputStream = new FileInputStream(file);
        fileInputStream.read(buf);
        fileInputStream.close();
        return buf;
    }


    @Test
    void testMultiSubtypeCreateAndAnswers() {
        final java.util.List<String> subtypes = java.util.Arrays.asList("_S3", "L840", "_CM");
        final ServiceInfoImpl info = new ServiceInfoImpl(
                "_matterc._udp.local.",
                "test-device",
                subtypes,
                5540,
                0,
                0,
                true,
                java.util.Collections.singletonMap("D", "1234"));

        assertEquals(3, info.getSubtypes().size());
        assertEquals(java.util.Arrays.asList("S3", "L840", "CM"), info.getSubtypes());
        // getSubtype() / getTypeWithSubtype() keep first for back-compat
        assertEquals("S3", info.getSubtype());
        assertEquals("_S3._sub._matterc._udp.local.", info.getTypeWithSubtype());
        assertEquals("test-device._matterc._udp.local.", info.getQualifiedName());

        final HostInfo host = HostInfo.newHostInfo(null, null, "test-host");
        // Announce (subType == null): one PTR per subtype + base PTR + SRV + TXT
        final java.util.Collection<DNSRecord> answers = info.answers(
                DNSRecordClass.CLASS_IN, true, 60, host, null);
        int subtypePtrs = 0;
        int basePtrs = 0;
        int srvs = 0;
        int txts = 0;
        for (final DNSRecord r : answers) {
            if (r instanceof DNSRecord.Pointer) {
                if (r.getName().contains("._sub.")) {
                    subtypePtrs++;
                } else {
                    basePtrs++;
                }
            } else if (r instanceof DNSRecord.Service) {
                srvs++;
            } else if (r instanceof DNSRecord.Text) {
                txts++;
            }
        }
        assertEquals(3, subtypePtrs, "expected one PTR per subtype on announce");
        assertEquals(1, basePtrs, "expected one base PTR");
        assertEquals(1, srvs, "expected one SRV");
        assertEquals(1, txts, "expected one TXT");

        // Question for a specific subtype: only that subtype PTR
        final java.util.Collection<DNSRecord> s3 = info.answers(
                DNSRecordClass.CLASS_IN, true, 60, host, "S3");
        int s3Ptrs = 0;
        for (final DNSRecord r : s3) {
            if (r instanceof DNSRecord.Pointer && r.getName().equalsIgnoreCase("_S3._sub._matterc._udp.local.")) {
                s3Ptrs++;
            }
        }
        assertEquals(1, s3Ptrs);

        // clone preserves full subtype list
        final ServiceInfoImpl copy = info.clone();
        assertEquals(info.getSubtypes(), copy.getSubtypes());

        // underscore normalization: leading _ stripped once
        final ServiceInfoImpl single = new ServiceInfoImpl(
                "_matterc._udp.local.", "x", "S3", 1, 0, 0, true, (byte[]) null);
        assertEquals("S3", single.getSubtype());
        assertEquals(java.util.Collections.singletonList("S3"), single.getSubtypes());
    }
}
