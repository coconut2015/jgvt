/*
 * Copyright (c) 2019-2026 Heng Yuan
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
package org.yuanheng.jgvt.export;

import java.io.File;

import org.yuanheng.jgvt.Controller;
import org.yuanheng.jgvt.Main;
import org.yuanheng.jgvt.Messages;

/**
 * @author	Heng Yuan
 */
public class SvgFileFilter extends ExportFileFilter
{
	public SvgFileFilter ()
	{
		super (".svg", Messages.get ("filter.svgName"));
	}

	@Override
	public void save (Controller controller, File file) throws Exception
	{
		new SvgExporter (controller.getGraph (), Main.pref.getExportNodes ()).save (file);
	}

	@Override
	public ExportFileFilterUI getUI ()
	{
		return null;
	}
}
