/*
 * Copyright (C) 2016-2022 the original author or authors. 
 *
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package com.viglet.turing.api.sn.console;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.viglet.turing.api.sn.bean.TurSNFieldExtType;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/sn/field/ext")
@Tag(name = "Semantic Navigation Field Ext", description = "Semantic Navigation Field Ext API")
public class TurSNFieldExtAPI {

	@Operation(summary = "Show a Semantic Navigation Site Field Ext Types")
	@GetMapping("/types")
	public List<TurSNFieldExtType> turSNFieldExtTypeGet() {
		List<TurSNFieldExtType> types = new ArrayList<>();
		types.add(new TurSNFieldExtType("STRING", "String"));
		types.add(new TurSNFieldExtType("TEXT", "Text"));
		types.add(new TurSNFieldExtType("INT", "Number"));
		types.add(new TurSNFieldExtType("DATE", "Date"));
		types.add(new TurSNFieldExtType("BOOL", "Boolean"));
		types.add(new TurSNFieldExtType("LONG", "Long"));
		types.add(new TurSNFieldExtType("FLOAT", "Float"));
		types.add(new TurSNFieldExtType("DOUBLE", "Double"));
		types.add(new TurSNFieldExtType("CURRENCY", "Currency"));
		types.add(new TurSNFieldExtType("DATE_RANGE", "Date Range"));
		return types;
	}
}