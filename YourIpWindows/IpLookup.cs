using System;
using System.Collections.Generic;
using System.Globalization;
using System.IO;
using System.Net;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Runtime.InteropServices;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;

namespace YourIpWindows
{
    internal sealed class IpLookup
    {
        private const string IpWhoisEndpoint = "https://ipwho.is/?lang=zh-CN"
            + "&fields=ip,success,country,country_code,region,city,connection.isp,connection.org";
        private const string GeoJsEndpoint = "https://get.geojs.io/v1/ip/geo";
        private const int RequestTimeoutMilliseconds = 4500;
        private const int MaximumResponseLength = 16384;
        private static readonly Regex Ipv4Pattern = new Regex(@"\A(?:0|[1-9][0-9]{0,2})(?:\.(?:0|[1-9][0-9]{0,2})){3}\z");
        private static readonly Regex Ipv6Pattern = new Regex(@"\A[0-9a-fA-F:.]{2,45}\z");
        private static readonly Regex CountryCodePattern = new Regex(@"\A[A-Za-z]{2}\z");
        private static readonly HashSet<string> ChinaNames = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            "中国", "中國", "中国大陆", "中國大陸", "中华人民共和国", "中華人民共和國",
            "China", "Mainland China", "China Mainland", "China (Mainland)",
            "People's Republic of China", "PR China", "P.R. China"
        };
        private static readonly HttpClient Client = CreateClient();

        private IpLookup()
        {
        }

        internal static Task<IpResult> FetchAsync(CancellationToken cancellationToken)
        {
            return FetchAsync(Client, cancellationToken);
        }

        internal static async Task<IpResult> FetchAsync(HttpClient client, CancellationToken cancellationToken)
        {
            cancellationToken.ThrowIfCancellationRequested();
            IpResult primary = null;
            IOException primaryError = null;
            try
            {
                var data = await RequestJsonAsync(client, IpWhoisEndpoint, cancellationToken).ConfigureAwait(false);
                primary = ParseIpWhois(data);
                if (primary.Country.Length > 0 && primary.Region.Length > 0)
                {
                    return primary;
                }
            }
            catch (IOException error)
            {
                primaryError = error;
            }

            try
            {
                string lookupPath = primary == null ? ".json" : "/" + primary.Ip + ".json";
                var data = await RequestJsonAsync(client, GeoJsEndpoint + lookupPath, cancellationToken)
                    .ConfigureAwait(false);
                IpResult fallback = ParseGeoJs(data);
                if (primary == null || (SameAddress(primary.Ip, fallback.Ip) && ImprovesLocation(primary, fallback)))
                {
                    return fallback;
                }
            }
            catch (IOException error)
            {
                if (primary == null)
                {
                    throw new IOException("Both IP lookup services failed.", new AggregateException(primaryError, error));
                }
            }

            cancellationToken.ThrowIfCancellationRequested();
            return primary;
        }

        private static HttpClient CreateClient()
        {
            ServicePointManager.SecurityProtocol = SecurityProtocolType.SystemDefault;
            var handler = new HttpClientHandler
            {
                AllowAutoRedirect = false,
                UseCookies = false,
                AutomaticDecompression = DecompressionMethods.GZip | DecompressionMethods.Deflate
            };
            return new HttpClient(handler)
            {
                Timeout = Timeout.InfiniteTimeSpan,
                MaxResponseContentBufferSize = MaximumResponseLength
            };
        }

        private static async Task<IDictionary<string, object>> RequestJsonAsync(
            HttpClient client, string endpoint, CancellationToken cancellationToken)
        {
            using (var deadline = CancellationTokenSource.CreateLinkedTokenSource(cancellationToken))
            {
                deadline.CancelAfter(RequestTimeoutMilliseconds);
                var request = ReadJsonAsync(client, endpoint, deadline.Token);
                var expired = Task.Delay(Timeout.Infinite, deadline.Token);
                if (await Task.WhenAny(request, expired).ConfigureAwait(false) == request)
                {
                    deadline.Cancel();
                    try
                    {
                        return await request.ConfigureAwait(false);
                    }
                    catch (OperationCanceledException error)
                    {
                        cancellationToken.ThrowIfCancellationRequested();
                        throw new IOException("IP lookup timed out.", error);
                    }
                }

                // A system DNS or proxy operation may finish after the screen stops waiting for it.
                ObserveFailure(request);
                cancellationToken.ThrowIfCancellationRequested();
                throw new IOException("IP lookup timed out.");
            }
        }

        private static void ObserveFailure(Task task)
        {
            task.ContinueWith(failed => failed.Exception.Handle(error => true), CancellationToken.None,
                TaskContinuationOptions.OnlyOnFaulted | TaskContinuationOptions.ExecuteSynchronously,
                TaskScheduler.Default);
        }

        private static async Task<IDictionary<string, object>> ReadJsonAsync(
            HttpClient client, string endpoint, CancellationToken cancellationToken)
        {
            using (var request = new HttpRequestMessage(HttpMethod.Get, endpoint))
            {
                request.Headers.Accept.Add(new MediaTypeWithQualityHeaderValue("application/json"));
                request.Headers.CacheControl = new CacheControlHeaderValue { NoCache = true, NoStore = true };
                request.Headers.UserAgent.ParseAdd("YourIp/1.0");

                try
                {
                    using (var response = await client.SendAsync(request, HttpCompletionOption.ResponseContentRead,
                        cancellationToken).ConfigureAwait(false))
                    {
                        if (response.StatusCode != HttpStatusCode.OK || response.Content == null)
                        {
                            throw new IOException("IP lookup service returned HTTP " + (int)response.StatusCode + ".");
                        }
                        string body = await response.Content.ReadAsStringAsync().ConfigureAwait(false);
                        cancellationToken.ThrowIfCancellationRequested();
                        return ParseJson(body);
                    }
                }
                catch (HttpRequestException error)
                {
                    throw new IOException("The IP lookup service could not be reached.", error);
                }
            }
        }

        private static IDictionary<string, object> ParseJson(string body)
        {
            if (body.Length > MaximumResponseLength)
            {
                throw new IOException("The IP lookup response was too large.");
            }

            try
            {
                var parser = new JavaScriptSerializer { MaxJsonLength = MaximumResponseLength, RecursionLimit = 16 };
                var data = parser.DeserializeObject(body) as IDictionary<string, object>;
                if (data == null)
                {
                    throw new IOException("The IP lookup did not return a JSON object.");
                }
                return data;
            }
            catch (ArgumentException error)
            {
                throw new IOException("Invalid IP lookup response.", error);
            }
            catch (InvalidOperationException error)
            {
                throw new IOException("Invalid IP lookup response.", error);
            }
        }

        private static IpResult ParseIpWhois(IDictionary<string, object> data)
        {
            if (!object.Equals(Value(data, "success"), true))
            {
                throw new IOException("IPWHOIS.io could not look up the address.");
            }
            var connection = Value(data, "connection") as IDictionary<string, object>;
            string network = Text(connection, "isp");
            if (network.Length == 0)
            {
                network = Text(connection, "org");
            }
            return new IpResult(ReadAddress(data), CountryName(data), Text(data, "region"),
                Text(data, "city"), network, "IPWHOIS.io");
        }

        private static IpResult ParseGeoJs(IDictionary<string, object> data)
        {
            return new IpResult(ReadAddress(data), CountryName(data), Text(data, "region"),
                Text(data, "city"), Text(data, "organization_name"), "GeoJS");
        }

        private static object Value(IDictionary<string, object> data, string key)
        {
            object value;
            return data != null && data.TryGetValue(key, out value) ? value : null;
        }

        private static string Text(IDictionary<string, object> data, string key)
        {
            string name = (Value(data, key) as string ?? string.Empty).Trim();
            if (name.Equals("unknown", StringComparison.OrdinalIgnoreCase)
                || name.Equals("null", StringComparison.OrdinalIgnoreCase)
                || name.Equals("n/a", StringComparison.OrdinalIgnoreCase) || name == "-")
            {
                return string.Empty;
            }
            return name;
        }

        private static string CountryName(IDictionary<string, object> data)
        {
            string name = Text(data, "country");
            RegionInfo region = FindRegion(Text(data, "country_code")) ?? FindRegion(name);
            if (region == null)
            {
                return ChinaNames.Contains(name.Replace('\u2019', '\'')) ? "中国" : name;
            }
            string code = region.TwoLetterISORegionName;
            if (code == "CN")
            {
                return "中国";
            }

            string localized = ChineseRegionName(code);
            if (localized.Length > 0)
            {
                return localized;
            }
            return name.Length > 0 && !CountryCodePattern.IsMatch(name) ? name : region.DisplayName;
        }

        private static RegionInfo FindRegion(string code)
        {
            if (!CountryCodePattern.IsMatch(code))
            {
                return null;
            }
            try
            {
                var region = new RegionInfo(code.ToUpperInvariant());
                return region.TwoLetterISORegionName.Equals(code, StringComparison.OrdinalIgnoreCase) ? region : null;
            }
            catch (ArgumentException)
            {
                return null;
            }
        }

        private static string ChineseRegionName(string code)
        {
            try
            {
                int error = 0;
                var name = new StringBuilder(128);
                int length = GetIcuDisplayCountry("und_" + code, "zh_CN", name, name.Capacity, ref error);
                string localized = name.ToString();
                return error <= 0 && length > 0 && !localized.Equals(code, StringComparison.OrdinalIgnoreCase)
                    ? localized : string.Empty;
            }
            catch (DllNotFoundException)
            {
                return string.Empty;
            }
            catch (EntryPointNotFoundException)
            {
                return string.Empty;
            }
        }

        [DefaultDllImportSearchPaths(DllImportSearchPath.System32)]
        [DllImport("icu.dll", EntryPoint = "uloc_getDisplayCountry", ExactSpelling = true,
            CharSet = CharSet.Ansi, CallingConvention = CallingConvention.Cdecl)]
        private static extern int GetIcuDisplayCountry(string locale, string displayLocale,
            [MarshalAs(UnmanagedType.LPWStr)] StringBuilder name, int capacity, ref int error);

        private static string ReadAddress(IDictionary<string, object> data)
        {
            string ip = Text(data, "ip");
            IPAddress parsed;
            if (!(Ipv4Pattern.IsMatch(ip) || (ip.IndexOf(':') >= 0 && Ipv6Pattern.IsMatch(ip)))
                || !IPAddress.TryParse(ip, out parsed))
            {
                throw new IOException("The IP lookup response did not contain a valid IP address.");
            }
            return ip;
        }

        private static bool SameAddress(string first, string second)
        {
            return IPAddress.Parse(first).Equals(IPAddress.Parse(second));
        }

        private static bool ImprovesLocation(IpResult primary, IpResult fallback)
        {
            return GeographyScore(fallback) > GeographyScore(primary)
                || (GeographyScore(primary) == 0 && primary.City.Length == 0 && fallback.City.Length > 0);
        }

        private static int GeographyScore(IpResult result)
        {
            return (result.Country.Length > 0 ? 2 : 0) + (result.Region.Length > 0 ? 1 : 0);
        }
    }

    internal sealed class IpResult
    {
        internal string Ip { get; private set; }
        internal string Country { get; private set; }
        internal string Region { get; private set; }
        internal string City { get; private set; }
        internal string Network { get; private set; }
        internal string Provider { get; private set; }

        internal IpResult(string ip, string country, string region, string city, string network, string provider)
        {
            Ip = ip;
            Country = country ?? string.Empty;
            Region = region ?? string.Empty;
            City = city ?? string.Empty;
            Network = network ?? string.Empty;
            Provider = provider;
        }
    }
}
