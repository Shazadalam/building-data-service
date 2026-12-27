package com.building.data.services.testBuilding.access;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/** Gives the rest of the chain the body that was already read. */
public final class BufferedRequest extends HttpServletRequestWrapper {

	private final ByteArrayInputStream body;

	private final ServletInputStream stream;

	public BufferedRequest(HttpServletRequest request, byte[] bytes) {
		super(request);
		this.body = new ByteArrayInputStream(bytes);
		this.stream = new ServletInputStream() {

			@Override
			public int read() {
				return BufferedRequest.this.body.read();
			}

			@Override
			public int read(byte[] target, int offset, int length) {
				return BufferedRequest.this.body.read(target, offset, length);
			}

			@Override
			public boolean isFinished() {
				return BufferedRequest.this.body.available() == 0;
			}

			@Override
			public boolean isReady() {
				return true;
			}

			@Override
			public void setReadListener(ReadListener listener) {
				throw new IllegalStateException("The buffered body is read synchronously");
			}

		};
	}

	@Override
	public ServletInputStream getInputStream() {
		return this.stream;
	}

	@Override
	public BufferedReader getReader() {
		String encoding = getCharacterEncoding();
		Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
		return new BufferedReader(new InputStreamReader(this.stream, charset));
	}

}
