/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
// The connection of the macro edited in the macro editor (openproject/js/connection.js), served to the browsers.
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const SOURCE = resolve(import.meta.dirname, "../../../main/resources/openproject/js/connection.js");

const REST_URL = "/xwiki/rest/wikis/xwiki/spaces/Space/pages/Page/projectmanagement/relations/client/openproject";

/**
 * Loads the module served to the browsers (an AMD module depending on jQuery).
 *
 * @param answer the answer of the REST resource giving the link of the edited page to an OpenProject project: a
 *     promise of the link, or failing with the error of the resource
 */
function loadConnection(answer = () => Promise.reject({ status: 404 })) {
  let module;
  const define = (dependencies, factory) => {
    module = factory({ getJSON: (url) => url === REST_URL + "?ancestors=true" ? answer() : Promise.reject({}) });
  };
  const pageURL = REST_URL.replace(/projectmanagement.*/, "");
  const XWiki = { currentDocument: { getRestURL: (path, query) => `${pageURL}${path}?${query}` } };
  new Function("define", "XWiki", readFileSync(SOURCE, "utf-8"))(define, XWiki);
  return module;
}

const connection = loadConnection();

const OFFERED = ["blue", "red"];

describe("isConnectionNamed", () => {
  it("names the connection when there are several connections", () => {
    expect(connection.isConnectionNamed({ connectionCount: 2, defaultConnection: "blue" })).toBe(true);
    expect(connection.isConnectionNamed({ connectionCount: 2, defaultConnection: "" })).toBe(true);
  });

  it("follows the default connection when there's a single connection", () => {
    expect(connection.isConnectionNamed({ connectionCount: 1, defaultConnection: "blue" })).toBe(false);
    expect(connection.isConnectionNamed({ connectionCount: 0, defaultConnection: "" })).toBe(false);
  });
});

describe("getPreselectedConnection", () => {
  const connections = { connectionCount: 2, defaultConnection: "blue" };

  it("preselects the connection of the page link", () => {
    expect(connection.getPreselectedConnection(connections, OFFERED, "red")).toBe("red");
  });

  it("preselects the default connection when the page has no link", () => {
    expect(connection.getPreselectedConnection(connections, OFFERED, "")).toBe("blue");
  });

  it("preselects the default connection when the connection of the page link doesn't exist anymore", () => {
    expect(connection.getPreselectedConnection(connections, OFFERED, "removed")).toBe("blue");
  });

  it("preselects nothing without page link nor default connection", () => {
    expect(connection.getPreselectedConnection({ connectionCount: 2, defaultConnection: "" }, OFFERED, "")).toBe("");
  });
});

describe("getLinkedConnection", () => {
  it("reads the connection of the page link, whose client parameters are serialized", async () => {
    const linked = loadConnection(() => Promise.resolve({ clientParams: '{"instance":" red "}' }));

    expect(await linked.getLinkedConnection()).toBe("red");
  });

  it("reads the connection of the page link, whose client parameters are parsed", async () => {
    const linked = loadConnection(() => Promise.resolve({ clientParams: { instance: "red" } }));

    expect(await linked.getLinkedConnection()).toBe("red");
  });

  it("is empty when the page has no link", async () => {
    expect(await connection.getLinkedConnection()).toBe("");
  });

  it("is empty when the link has no connection or can't be read", async () => {
    expect(await loadConnection(() => Promise.resolve({ clientParams: "" })).getLinkedConnection()).toBe("");
    expect(await loadConnection(() => Promise.resolve({ clientParams: "{" })).getLinkedConnection()).toBe("");
    expect(await loadConnection(() => Promise.reject({ status: 500 })).getLinkedConnection()).toBe("");
  });
});
