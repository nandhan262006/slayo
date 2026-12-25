/** @type {import('next').NextConfig} */
const AUTH_SERVICE_URL =
  process.env.AUTH_SERVICE_URL || "http://localhost:8001";

const nextConfig = {
  async rewrites() {
    return [
      {
        source: "/api/spring-auth/:path*",
        destination: `${AUTH_SERVICE_URL}/auth/:path*`,
      },
      {
        source: "/api/gallery/:path*",
        destination: `${AUTH_SERVICE_URL}/gallery/:path*`,
      },
      {
        source: "/api/events/:path*",
        destination: `${AUTH_SERVICE_URL}/events/:path*`,
      },
    ];
  },
};

export default nextConfig;
