package com.liskovsoft.sharedutils.okhttp.fakesni;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.Collections;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * SSLSocketFactory that replaces the TLS SNI with a decoy name for hosts where
 * the real SNI is filtered, while the URL host (and therefore the Host/
 * :authority header OkHttp writes and the certificate check OkHttp performs)
 * stays the real one. All other hosts keep their real SNI untouched.
 */
public final class FakeSniSocketFactory extends SSLSocketFactory {

    private final SSLSocketFactory delegate;

    public FakeSniSocketFactory() {
        this.delegate = (SSLSocketFactory) SSLSocketFactory.getDefault();
    }

    @Override
    public String[] getDefaultCipherSuites() {
        return delegate.getDefaultCipherSuites();
    }

    @Override
    public String[] getSupportedCipherSuites() {
        return delegate.getSupportedCipherSuites();
    }

    @Override
    public Socket createSocket(Socket socket, String host, int port, boolean autoClose)
            throws IOException {
        SSLSocket ssl = (SSLSocket) delegate.createSocket(socket, host, port, autoClose);
        applyDecoy(ssl, host);
        return ssl;
    }

    @Override
    public Socket createSocket(String host, int port) throws IOException {
        SSLSocket ssl = (SSLSocket) delegate.createSocket(host, port);
        applyDecoy(ssl, host);
        return ssl;
    }

    @Override
    public Socket createSocket(String host, int port, InetAddress localHost, int localPort)
            throws IOException {
        SSLSocket ssl = (SSLSocket) delegate.createSocket(host, port, localHost, localPort);
        applyDecoy(ssl, host);
        return ssl;
    }

    @Override
    public Socket createSocket(InetAddress host, int port) throws IOException {
        SSLSocket ssl = (SSLSocket) delegate.createSocket(host, port);
        applyDecoy(ssl, host != null ? host.getHostName() : null);
        return ssl;
    }

    @Override
    public Socket createSocket(InetAddress address, int port, InetAddress localAddress,
                               int localPort) throws IOException {
        SSLSocket ssl = (SSLSocket) delegate.createSocket(address, port, localAddress, localPort);
        applyDecoy(ssl, address != null ? address.getHostName() : null);
        return ssl;
    }

    private static void applyDecoy(SSLSocket ssl, String host) {
        if (ssl == null || host == null || !FakeSni.needsSpoof(host)) {
            return;
        }
        SSLParameters parameters = ssl.getSSLParameters();
        parameters.setServerNames(Collections.singletonList(
                new SNIHostName(FakeSni.forHost(host))));
        ssl.setSSLParameters(parameters);
    }
}
