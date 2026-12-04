/*
 * Copyright (C) 2016-2021 the original author or authors. 
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.viglet.turing.commons.se.similar;

import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serializable;

/**
 * More Like This feature of Solr.
 * 
 * @since 0.3.4
 */

@Builder
@Setter
@Getter
public class TurSESimilarResult implements Serializable {

	private String id;
	private String title;
	private String type;
	private String url;
	/**
	 * T1409: the document's image, read from the site's default image field
	 * ({@code image} when it names none); {@code null} when the document has none.
	 */
	private String image;
	/**
	 * T1409: the document's summary, read from the site's default description field
	 * ({@code abstract} when it names none); {@code null} when the document has none.
	 */
	private String excerpt;

	@Override
	public String toString() {
		return "TurSESimilarResult{" +
				"id='" + id + '\'' +
				", title='" + title + '\'' +
				", type='" + type + '\'' +
				", url='" + url + '\'' +
				", image='" + image + '\'' +
				", excerpt='" + excerpt + '\'' +
				'}';
	}
}
